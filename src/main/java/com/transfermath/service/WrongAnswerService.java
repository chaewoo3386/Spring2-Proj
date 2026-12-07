package com.transfermath.service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.WrongAnswerFilter;
import com.transfermath.dto.WrongAnswerListView;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.WrongAnswerRepository;

import lombok.RequiredArgsConstructor;

/**
 * 오답노트 비즈니스 로직.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WrongAnswerService {

    private final WrongAnswerRepository wrongAnswerRepository;

    /**
     * 채점 결과를 오답노트에 반영한다. (문제 제출 시 SolveService 가 호출)
     *  - 틀림: 처음이면 오답노트에 추가, 이미 있으면 틀린 횟수 +1 (복습 완료 해제)
     *  - 맞힘: 오답노트에 있는 문제면 복습 완료로 표시, 없으면 아무것도 하지 않음
     */
    @Transactional
    public void record(User user, Problem problem, boolean correct) {
        Optional<WrongAnswer> existing = wrongAnswerRepository.findByUserIdAndProblemId(user.getId(), problem.getId());

        if (correct) {
            existing.ifPresent(WrongAnswer::markAsReviewed);
            return;
        }

        if (existing.isPresent()) {
            existing.get().increaseWrongCount(); // 변경 감지로 UPDATE
        } else {
            wrongAnswerRepository.save(WrongAnswer.builder().user(user).problem(problem).build());
        }
    }

    /**
     * 오답노트 목록 (최근 순).
     * @param all true: 전체, false: 아직 복습하지 않은 문제만
     */
    public List<WrongAnswer> findList(Long userId, boolean all) {
        if (all) {
            return wrongAnswerRepository.findByUserIdOrderByIdDesc(userId);
        }
        return wrongAnswerRepository.findByUserIdAndReviewedFalseOrderByIdDesc(userId);
    }

    /**
     * 오답노트 목록 화면 (과목·상태로 거른 목록과 버튼 옆의 개수).
     * 오답노트는 틀린 문제의 과목(미적분, 다변수 미적분, 선형대수, 공학수학)으로 자동으로 나뉜다.
     * 한 회원의 오답노트는 문제 수보다 많을 수 없으므로, 한 번에 불러온 뒤 메모리에서 거르고 센다.
     */
    public WrongAnswerListView findList(Long userId, WrongAnswerFilter filter) {
        List<WrongAnswer> mine = wrongAnswerRepository.findByUserIdOrderByIdDesc(userId); // 문제도 함께 조회

        // 과목별 개수: 지금 고른 상태(복습할 문제 / 모든 문제)로 센다
        Map<MathSubject, Long> subjectCounts = new EnumMap<>(MathSubject.class);
        for (MathSubject subject : MathSubject.values()) {
            subjectCounts.put(subject, 0L);
        }
        List<WrongAnswer> inStatus = mine.stream().filter(filter::matchesStatus).toList();
        inStatus.forEach(w -> subjectCounts.merge(w.getProblem().getSubject(), 1L, Long::sum));

        // 상태별 개수: 지금 고른 과목 안에서 센다
        List<WrongAnswer> inSubject = mine.stream().filter(filter::matchesSubject).toList();
        long notReviewed = inSubject.stream().filter(w -> !w.isReviewed()).count();

        List<WrongAnswer> shown = inSubject.stream().filter(filter::matchesStatus).toList();
        return new WrongAnswerListView(shown, subjectCounts, inStatus.size(), notReviewed, inSubject.size());
    }

    public long countAll(Long userId) {
        return wrongAnswerRepository.countByUserId(userId);
    }

    public long countNotReviewed(Long userId) {
        return wrongAnswerRepository.countByUserIdAndReviewedFalse(userId);
    }

    /**
     * 오답노트 1개 조회. 본인 것만 볼 수 있다.
     * @throws NotFoundException 없거나 다른 회원의 오답노트인 경우
     */
    public WrongAnswer findOne(Long id, Long userId) {
        WrongAnswer wrongAnswer = wrongAnswerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("오답노트", id));

        if (!wrongAnswer.getUser().getId().equals(userId)) {
            throw new NotFoundException("오답노트", id);
        }
        return wrongAnswer;
    }

    /**
     * 회원 + 문제로 오답노트 조회 (풀이 결과 화면의 안내에 사용). 없으면 빈 Optional.
     */
    public Optional<WrongAnswer> findByUserAndProblem(Long userId, Long problemId) {
        return wrongAnswerRepository.findByUserIdAndProblemId(userId, problemId);
    }

    /**
     * 메모 수정. 비어 있으면 메모를 지운다(null).
     */
    @Transactional
    public void updateMemo(Long id, Long userId, String memo) {
        String memoToSave = (memo == null || memo.isBlank()) ? null : memo.trim();
        findOne(id, userId).updateMemo(memoToSave);
    }

    /**
     * 복습 완료 표시.
     */
    @Transactional
    public void markAsReviewed(Long id, Long userId) {
        findOne(id, userId).markAsReviewed();
    }
}
