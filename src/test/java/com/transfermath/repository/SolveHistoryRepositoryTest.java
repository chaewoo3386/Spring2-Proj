package com.transfermath.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;

/**
 * SolveHistoryRepository 테스트.
 * 실제 Oracle DB를 사용하고, 테스트가 끝나면 자동으로 롤백된다. (UserRepositoryTest 설명 참고)
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class SolveHistoryRepositoryTest {

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private TestEntityManager em;

    private User student;
    private User otherStudent;
    private Problem problem1;
    private Problem problem2;

    // 각 테스트 전에 회원 2명, 문제 2개를 저장해 둔다
    @BeforeEach
    void setUp() {
        student = em.persist(createUser("junit_solver01"));
        otherStudent = em.persist(createUser("junit_solver02"));
        problem1 = em.persist(createProblem("junit 문제1"));
        problem2 = em.persist(createProblem("junit 문제2"));
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId)
                .password("test-password")
                .name("테스트학생")
                .email(loginId + "@test.com")
                .build();
    }

    private Problem createProblem(String title) {
        return Problem.builder()
                .title(title)
                .content("$\\int_0^1 x^2\\,dx$ 의 값을 구하시오.")
                .subject(MathSubject.CALCULUS)
                .difficulty(Difficulty.EASY)
                .type(ProblemType.SHORT_ANSWER)
                .answer("1/3")
                .build();
    }

    private SolveHistory createHistory(User user, Problem problem, String submittedAnswer, boolean correct) {
        return SolveHistory.builder()
                .user(user)
                .problem(problem)
                .submittedAnswer(submittedAnswer)
                .correct(correct)
                .build();
    }

    @Test
    @DisplayName("풀이 기록을 저장하고, 조회한 기록에서 회원과 문제 정보를 가져올 수 있다")
    void saveAndFind() {
        SolveHistory saved = solveHistoryRepository.save(createHistory(student, problem1, "1/3", true));
        em.flush(); // INSERT SQL 실행
        em.clear(); // 1차 캐시를 비워서 아래 조회가 실제 DB에서 SELECT 하도록 함

        SolveHistory found = solveHistoryRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getSubmittedAnswer()).isEqualTo("1/3");
        assertThat(found.isCorrect()).isTrue();
        assertThat(found.getCreatedAt()).isNotNull(); // 푼 시각
        // LAZY 로딩: 아래에서 getLoginId(), getTitle()을 호출하는 순간 USERS, PROBLEMS를 SELECT 한다
        assertThat(found.getUser().getLoginId()).isEqualTo("junit_solver01");
        assertThat(found.getProblem().getTitle()).isEqualTo("junit 문제1");
    }

    @Test
    @DisplayName("회원의 풀이 기록을 최근 순으로 조회하며, 다른 회원의 기록은 포함되지 않는다")
    void findByUserId() {
        SolveHistory first = solveHistoryRepository.save(createHistory(student, problem1, "1", false));
        SolveHistory second = solveHistoryRepository.save(createHistory(student, problem2, "1/3", true));
        SolveHistory third = solveHistoryRepository.save(createHistory(student, problem1, "1/3", true));
        solveHistoryRepository.save(createHistory(otherStudent, problem1, "1/3", true));
        em.flush();
        em.clear();

        List<SolveHistory> result = solveHistoryRepository.findByUserIdOrderByIdDesc(student.getId());

        assertThat(result).extracting(SolveHistory::getId)
                .containsExactly(third.getId(), second.getId(), first.getId());
    }

    @Test
    @DisplayName("회원이 특정 문제를 푼 기록만 최근 순으로 조회할 수 있다 (틀린 뒤 다시 풀어서 맞힌 경우)")
    void findByUserIdAndProblemId() {
        solveHistoryRepository.save(createHistory(student, problem1, "1", false));    // 1차: 오답
        solveHistoryRepository.save(createHistory(student, problem2, "1/3", true));   // 다른 문제
        solveHistoryRepository.save(createHistory(student, problem1, "1/3", true));   // 2차: 정답
        em.flush();
        em.clear();

        List<SolveHistory> result =
                solveHistoryRepository.findByUserIdAndProblemIdOrderByIdDesc(student.getId(), problem1.getId());

        assertThat(result).hasSize(2);
        assertThat(result.get(0).isCorrect()).isTrue();  // 가장 최근 풀이: 정답
        assertThat(result.get(1).isCorrect()).isFalse(); // 처음 풀이: 오답
    }

    @Test
    @DisplayName("풀이 기록이 있는 문제는 삭제할 수 없다 (외래키 제약조건)")
    void cannotDeleteProblemWithHistory() {
        solveHistoryRepository.saveAndFlush(createHistory(student, problem1, "1/3", true));
        // 1차 캐시에 풀이 기록이 남아 있으면 Hibernate가 DB에 가기 전에 먼저 막아버리므로(TransientObjectException),
        // 캐시를 비운 뒤 삭제해서 DB의 외래키 제약조건이 막는지 확인한다
        em.clear();

        problemRepository.deleteById(problem1.getId());

        // DELETE는 flush 시점에 실행되며, 자식 레코드가 있으므로 ORA-02292 발생
        assertThatThrownBy(() -> problemRepository.flush())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("FK_SOLVE_HISTORIES_PROBLEM");
    }
}
