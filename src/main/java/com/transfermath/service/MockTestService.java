package com.transfermath.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.form.MockTestForm;
import com.transfermath.entity.MockTest;
import com.transfermath.entity.Problem;
import com.transfermath.exception.BusinessException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;

import lombok.RequiredArgsConstructor;

/**
 * 모의고사(시험지) 관리 비즈니스 로직. (목록, 조회, 등록, 삭제)
 * 학생의 응시와 채점은 MockTestAttemptService 에서 처리한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MockTestService {

    private final MockTestRepository mockTestRepository;
    private final MockTestAttemptRepository attemptRepository;
    private final ProblemRepository problemRepository;

    /** 모의고사 목록 (최신 순, 문항 포함) */
    public List<MockTest> findAll() {
        return mockTestRepository.findAllByOrderByIdDesc();
    }

    /**
     * 모의고사 1개 조회 (문항과 문제 내용 포함).
     * @throws NotFoundException 해당 번호의 모의고사가 없는 경우
     */
    public MockTest findWithProblems(Long id) {
        return mockTestRepository.findWithProblemsById(id)
                .orElseThrow(() -> new NotFoundException("모의고사", id));
    }

    /** 응시 기록 수 */
    public long countAttempts(Long mockTestId) {
        return attemptRepository.countByMockTestId(mockTestId);
    }

    /** 등록 화면에 보여줄 전체 문제 (과목 순 → 문제 ID 순) */
    public List<Problem> findAllProblems() {
        return problemRepository.findAll().stream()
                .sorted(Comparator.comparing(Problem::getSubject).thenComparing(Problem::getId))
                .toList();
    }

    /**
     * 모의고사 등록. 문항 번호를 입력한 문제만 출제한다.
     * (문항 번호와 배점은 Controller 에서 이미 검증한 상태로 들어온다)
     *
     * @return 저장된 모의고사 번호
     * @throws NotFoundException 선택한 문제가 그사이 삭제된 경우
     */
    @Transactional
    public Long create(MockTestForm form) {
        MockTest mockTest = MockTest.builder()
                .title(form.getTitle())
                .description(form.getDescription())
                .timeLimitMinutes(form.getTimeLimitMinutes())
                .build();

        // 선택한 문제들을 한 번에 조회해서 ID 로 찾을 수 있게 Map 으로 만든다
        List<Long> problemIds = form.getSelectedProblemIds();
        Map<Long, Problem> problems = problemRepository.findAllById(problemIds).stream()
                .collect(Collectors.toMap(Problem::getId, Function.identity()));

        for (Long problemId : problemIds) { // 문항 번호 순
            Problem problem = problems.get(problemId);
            if (problem == null) {
                throw new NotFoundException("문제", problemId);
            }
            mockTest.addProblem(problem, form.getNumbers().get(problemId), form.getPoints().get(problemId));
        }

        return mockTestRepository.save(mockTest).getId(); // 문항은 cascade 로 함께 저장된다
    }

    /**
     * 모의고사 삭제 (문항 구성도 함께 삭제된다).
     * @throws BusinessException 응시 기록이 있는 경우
     */
    @Transactional
    public void delete(Long id) {
        MockTest mockTest = mockTestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("모의고사", id));
        // 삭제하면 학생들의 점수와 답안 기록이 함께 사라지므로 막는다
        if (attemptRepository.countByMockTestId(id) > 0) {
            throw new BusinessException("응시 기록이 있는 모의고사는 삭제할 수 없습니다.");
        }
        mockTestRepository.delete(mockTest);
    }
}
