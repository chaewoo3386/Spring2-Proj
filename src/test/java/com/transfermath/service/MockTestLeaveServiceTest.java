package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * 시험 화면 이탈 기록 테스트 (MockTestAttemptService.recordLeave).
 * 진행 중인 본인 응시만 이탈 횟수가 늘고, 제출·시간 초과 후에는 늘지 않는지 확인한다.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class MockTestLeaveServiceTest {

    @Autowired
    private MockTestAttemptService attemptService;

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private User otherStudent;
    private MockTest mockTest; // 1문항 (주관식, 정답 1) / 60분

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_leave_svc01"));
        otherStudent = userRepository.save(createUser("junit_leave_svc02"));

        Problem problem = problemRepository.save(Problem.builder()
                .title("junit 이탈 문제").content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build());
        mockTest = MockTest.builder().title("junit 이탈 모의고사").timeLimitMinutes(60).build();
        mockTest.addProblem(problem, 1, 5);
        mockTestRepository.save(mockTest);
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("테스트학생")
                .email(loginId + "@test.com").build();
    }

    private MockTestAttempt startedAt(LocalDateTime startedAt) {
        return attemptRepository.saveAndFlush(MockTestAttempt.builder()
                .user(student).mockTest(mockTest).startedAt(startedAt).build());
    }

    // DB 에 저장된 이탈 횟수 (영속성 컨텍스트를 비우고 다시 읽는다)
    private int leaveCountInDb(Long attemptId) {
        em.flush();
        em.clear();
        return attemptRepository.findById(attemptId).orElseThrow().getLeaveCount();
    }

    @Test
    @DisplayName("시험을 시작하면 이탈 횟수는 0이다")
    void startsWithZero() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());

        assertThat(leaveCountInDb(attemptId)).isZero();
    }

    @Test
    @DisplayName("진행 중인 응시는 이탈할 때마다 1씩 늘고, 누적 횟수를 돌려준다")
    void recordLeave() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());

        assertThat(attemptService.recordLeave(attemptId, student.getId())).isEqualTo(1);
        assertThat(attemptService.recordLeave(attemptId, student.getId())).isEqualTo(2);
        assertThat(attemptService.recordLeave(attemptId, student.getId())).isEqualTo(3);
        assertThat(leaveCountInDb(attemptId)).isEqualTo(3);
    }

    @Test
    @DisplayName("이탈 횟수는 응시 기록에 저장되어, 시험 화면을 다시 열어도(새로고침) 유지된다")
    void keptAfterReload() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());
        attemptService.recordLeave(attemptId, student.getId());
        em.flush();
        em.clear();

        // 같은 모의고사를 다시 시작하면 진행 중인 같은 응시로 이어서 풀고, 이탈 횟수도 그대로
        Long resumedId = attemptService.start(student.getId(), mockTest.getId());
        assertThat(resumedId).isEqualTo(attemptId);
        assertThat(attemptService.findAttempt(resumedId, student.getId()).getLeaveCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("제출한 뒤에는 이탈 횟수가 늘지 않고 지금 횟수만 돌려준다")
    void notAfterSubmit() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());
        attemptService.recordLeave(attemptId, student.getId());
        attemptService.submit(attemptId, student.getId(), Map.of(mockTest.getProblems().get(0).getId(), "1"));

        assertThat(attemptService.recordLeave(attemptId, student.getId())).isEqualTo(1);
        assertThat(leaveCountInDb(attemptId)).isEqualTo(1);
    }

    @Test
    @DisplayName("제한 시간이 지난 응시(시간 초과)는 이탈 횟수가 늘지 않는다")
    void notAfterTimeOver() {
        MockTestAttempt expired = startedAt(LocalDateTime.now().minusMinutes(90)); // 60분 시험

        assertThat(attemptService.recordLeave(expired.getId(), student.getId())).isZero();
        assertThat(leaveCountInDb(expired.getId())).isZero();
    }

    @Test
    @DisplayName("다른 회원의 응시나 없는 응시는 기록할 수 없다 (NotFoundException → 404)")
    void otherStudentsAttempt() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());

        assertThatThrownBy(() -> attemptService.recordLeave(attemptId, otherStudent.getId()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> attemptService.recordLeave(-1L, student.getId()))
                .isInstanceOf(NotFoundException.class);
        assertThat(leaveCountInDb(attemptId)).isZero();
    }
}
