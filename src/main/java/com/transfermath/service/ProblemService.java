package com.transfermath.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.form.ProblemForm;
import com.transfermath.entity.Problem;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.exception.BusinessException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.ProblemReportRepository;
import com.transfermath.repository.ProblemRepository;

import lombok.RequiredArgsConstructor;

/**
 * 문제 관리(등록/조회/수정/삭제) 비즈니스 로직.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProblemService {

    // 목록 한 페이지에 보여줄 문제 수
    private static final int PAGE_SIZE = 10;

    // 페이지 번호 상한: DB 에서 건너뛸 행 수(페이지 번호 × PAGE_SIZE)는 int 범위를 넘을 수 없다
    private static final int MAX_PAGE = Integer.MAX_VALUE / PAGE_SIZE;

    private final ProblemRepository problemRepository;
    private final ProblemReportRepository problemReportRepository;

    /**
     * 문제 목록 (최신 순, 페이지 단위).
     * @param page 0부터 시작하는 페이지 번호
     */
    public Page<Problem> findPage(int page) {
        return findPage(null, page);
    }

    /**
     * 과목별 문제 목록 (최신 순, 페이지 단위).
     * @param subject 과목 (null 이면 전체 과목)
     * @param page    0부터 시작하는 페이지 번호
     */
    public Page<Problem> findPage(MathSubject subject, int page) {
        PageRequest pageRequest = pageRequest(page);
        if (subject == null) {
            return problemRepository.findAll(pageRequest);
        }
        return problemRepository.findBySubject(subject, pageRequest);
    }

    /**
     * 해설 모음: 회원이 한 번이라도 푼 문제 목록 (최신 순, 페이지 단위).
     * @param subject 과목 (null 이면 전체 과목)
     * @param page    0부터 시작하는 페이지 번호
     */
    public Page<Problem> findSolvedPage(Long userId, MathSubject subject, int page) {
        PageRequest pageRequest = pageRequest(page);
        if (subject == null) {
            return problemRepository.findSolvedBy(userId, pageRequest);
        }
        return problemRepository.findSolvedBy(userId, subject, pageRequest);
    }

    // 한 페이지 PAGE_SIZE 개, 최신 순 (페이지 번호가 음수면 첫 페이지, 상한을 넘으면 상한으로)
    private PageRequest pageRequest(int page) {
        return PageRequest.of(Math.min(Math.max(page, 0), MAX_PAGE), PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
    }

    /**
     * 문제 1개 조회.
     * @throws NotFoundException 해당 번호의 문제가 없는 경우
     */
    public Problem findById(Long id) {
        return problemRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("문제", id));
    }

    /**
     * 문제 등록.
     * @return 저장된 문제 번호
     */
    @Transactional
    public Long create(ProblemForm form) {
        Problem problem = Problem.builder()
                .title(form.getTitle())
                .content(form.getContent())
                .subject(form.getSubject())
                .difficulty(form.getDifficulty())
                .type(form.getType())
                .choice1(choiceToSave(form, form.getChoice1()))
                .choice2(choiceToSave(form, form.getChoice2()))
                .choice3(choiceToSave(form, form.getChoice3()))
                .choice4(choiceToSave(form, form.getChoice4()))
                .choice5(choiceToSave(form, form.getChoice5()))
                .answer(form.getAnswer())
                .explanation(form.getExplanation())
                .source(form.getSource())
                .build();

        return problemRepository.save(problem).getId();
    }

    /**
     * 문제 수정. 조회한 Entity 의 값을 바꾸면 트랜잭션이 끝날 때 변경 감지로 UPDATE 된다.
     */
    @Transactional
    public void update(Long id, ProblemForm form) {
        Problem problem = findById(id);
        problem.update(
                form.getTitle(), form.getContent(), form.getSubject(), form.getDifficulty(), form.getType(),
                choiceToSave(form, form.getChoice1()),
                choiceToSave(form, form.getChoice2()),
                choiceToSave(form, form.getChoice3()),
                choiceToSave(form, form.getChoice4()),
                choiceToSave(form, form.getChoice5()),
                form.getAnswer(), form.getExplanation(), form.getSource());
    }

    /**
     * 문제 삭제.
     * 풀이 기록/오답노트/모의고사에서 사용 중인 문제는 DB 외래키 제약조건이 삭제를 막는다. (ORA-02292)
     * 이 문제의 오류 신고는 함께 삭제한다. (삭제가 막히면 트랜잭션이 롤백되어 신고도 그대로 남는다)
     *
     * @throws BusinessException 다른 곳에서 사용 중인 문제인 경우
     */
    @Transactional
    public void delete(Long id) {
        Problem problem = findById(id);
        try {
            problemReportRepository.deleteByProblemId(id);
            problemRepository.delete(problem);
            problemRepository.flush(); // DELETE SQL 을 지금 실행해서 외래키 위반 여부를 바로 확인한다
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException("풀이 기록, 오답노트 또는 모의고사에서 사용 중인 문제는 삭제할 수 없습니다.");
        }
    }

    // 주관식이면 보기를 저장하지 않는다 (폼에 보기를 입력했더라도 null 로 저장)
    private String choiceToSave(ProblemForm form, String choice) {
        return (form.getType() == ProblemType.MULTIPLE_CHOICE) ? choice : null;
    }
}
