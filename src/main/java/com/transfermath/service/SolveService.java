package com.transfermath.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.grading.AnswerGrader;

import lombok.RequiredArgsConstructor;

/**
 * 문제풀이(답 제출, 채점, 풀이 기록 조회) 비즈니스 로직.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SolveService {

    private final SolveHistoryRepository solveHistoryRepository;
    private final ProblemRepository problemRepository;
    private final UserRepository userRepository;
    private final AnswerGrader answerGrader;
    private final WrongAnswerService wrongAnswerService;

    /**
     * 답 제출: 채점한 뒤 풀이 기록(SOLVE_HISTORIES)에 저장하고, 오답노트(WRONG_ANSWERS)에 반영한다.
     * 두 저장은 한 트랜잭션이므로 하나라도 실패하면 둘 다 취소된다.
     *
     * @return 저장된 풀이 기록 번호 (결과 화면에서 사용)
     */
    @Transactional
    public Long solve(Long userId, Long problemId, String answer) {
        Problem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new NotFoundException("문제", problemId));
        // 회원을 잠그고 채점한다. 같은 회원이 같은 문제를 거의 동시에 두 번 제출해도(탭 두 개 등) 앞의 채점이 끝난 뒤에
        // 다음 채점을 하므로, 오답노트(회원·문제당 1행, UNIQUE)에 둘 다 새로 추가하려다 오류 나지 않고 틀린 횟수가 2회가 된다
        User user = userRepository.findWithLockById(userId).orElseThrow();

        String submittedAnswer = answer.trim();
        boolean correct = answerGrader.isCorrect(problem, submittedAnswer); // 자동 채점

        SolveHistory history = SolveHistory.builder()
                .user(user)
                .problem(problem)
                .submittedAnswer(submittedAnswer)
                .correct(correct)
                .build();
        Long historyId = solveHistoryRepository.save(history).getId();

        wrongAnswerService.record(user, problem, correct); // 틀리면 오답노트에 추가, 맞히면 복습 완료

        return historyId;
    }

    /**
     * 풀이 결과 조회. 본인의 풀이 기록만 볼 수 있다.
     *
     * @throws NotFoundException 기록이 없거나 다른 회원의 기록인 경우
     */
    public SolveHistory findResult(Long historyId, Long userId) {
        SolveHistory history = solveHistoryRepository.findById(historyId)
                .orElseThrow(() -> new NotFoundException("풀이 기록", historyId));

        if (!history.getUser().getId().equals(userId)) {
            throw new NotFoundException("풀이 기록", historyId);
        }
        return history;
    }

    /**
     * 회원이 한 문제를 푼 기록 (최근 순).
     */
    public List<SolveHistory> findHistories(Long userId, Long problemId) {
        return solveHistoryRepository.findByUserIdAndProblemIdOrderByIdDesc(userId, problemId);
    }

    /**
     * 문제 목록에 표시할 "최근 풀이 결과".
     *
     * @return key: 문제 번호, value: 가장 최근 풀이의 정답 여부 (푼 적 없는 문제는 Map 에 없음)
     */
    public Map<Long, Boolean> findLastResults(Long userId, List<Problem> problems) {
        Map<Long, Boolean> results = new HashMap<>();

        List<Long> problemIds = problems.stream().map(Problem::getId).toList();
        if (problemIds.isEmpty()) {
            return results; // 문제가 없으면 조회하지 않는다 (IN () 은 SQL 오류)
        }

        // 오래된 기록부터 차례로 덮어쓰면, 문제마다 가장 최근 풀이 결과만 남는다
        for (SolveHistory history : solveHistoryRepository.findByUserIdAndProblemIdInOrderByIdAsc(userId, problemIds)) {
            results.put(history.getProblem().getId(), history.isCorrect());
        }
        return results;
    }
}
