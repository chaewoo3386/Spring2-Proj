package com.transfermath.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAnswer;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.MockTestProblem;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;

/**
 * MockTestAttemptRepository(모의고사 응시 기록) 테스트.
 * 실제 Oracle DB를 사용하고, 테스트가 끝나면 자동으로 롤백된다. (UserRepositoryTest 설명 참고)
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class MockTestAttemptRepositoryTest {

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private TestEntityManager em;

    private User student;
    private User otherStudent;
    private MockTest mockTest; // 2문항 (3점, 4점)

    @BeforeEach
    void setUp() {
        student = em.persist(createUser("junit_attempt01"));
        otherStudent = em.persist(createUser("junit_attempt02"));

        mockTest = MockTest.builder().title("junit 응시 모의고사").timeLimitMinutes(60).build();
        mockTest.addProblem(em.persist(createProblem("junit 응시 문제1")), 1, 3);
        mockTest.addProblem(em.persist(createProblem("junit 응시 문제2")), 2, 4);
        mockTestRepository.save(mockTest);
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("테스트학생")
                .email(loginId + "@test.com").build();
    }

    private Problem createProblem(String title) {
        return Problem.builder()
                .title(title).content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build();
    }

    private MockTestAttempt createAttempt(User user) {
        return MockTestAttempt.builder().user(user).mockTest(mockTest).startedAt(LocalDateTime.now()).build();
    }

    private MockTestProblem item(int index) {
        return mockTest.getProblems().get(index);
    }

    @Test
    @DisplayName("제출한 응시 기록을 저장하면 문항별 답안도 함께 저장된다 (풀지 않은 문항은 답이 null)")
    void saveWithAnswers() {
        MockTestAttempt attempt = createAttempt(student);
        attempt.addAnswer(item(0), "1", true);
        attempt.addAnswer(item(1), null, false); // 풀지 않음
        attempt.submit(LocalDateTime.now());

        Long id = attemptRepository.save(attempt).getId(); // 답안은 cascade 로 함께 저장
        em.flush();
        em.clear();

        MockTestAttempt found = attemptRepository.findById(id).orElseThrow();
        assertThat(found.getScore()).isEqualTo(3);
        assertThat(found.getCorrectCount()).isEqualTo(1);
        assertThat(found.getSubmittedAt()).isNotNull();
        assertThat(found.getAnswers()).extracting(MockTestAnswer::getSubmittedAnswer)
                .containsExactlyInAnyOrder("1", null);
    }

    @Test
    @DisplayName("한 응시에서 같은 문항의 답안을 두 번 저장할 수 없다 (UNIQUE 제약조건)")
    void duplicateAnswerFails() {
        MockTestAttempt attempt = createAttempt(student);
        attempt.addAnswer(item(0), "1", true);
        attempt.addAnswer(item(0), "2", false); // 같은 문항

        assertThatThrownBy(() -> attemptRepository.saveAndFlush(attempt))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("UK_MOCK_TEST_ANSWERS_ITEM");
    }

    @Test
    @DisplayName("한 모의고사에 대한 내 응시 기록을 최근 순으로, 제출한 기록만 따로 조회할 수 있다")
    void findAttempts() {
        MockTestAttempt first = createAttempt(student);
        first.submit(LocalDateTime.now());
        attemptRepository.save(first);
        MockTestAttempt second = attemptRepository.save(createAttempt(student)); // 진행 중 (제출 전)
        attemptRepository.save(createAttempt(otherStudent));                     // 다른 회원
        em.flush();
        em.clear();

        assertThat(attemptRepository.findByUserIdAndMockTestIdOrderByIdDesc(student.getId(), mockTest.getId()))
                .extracting(MockTestAttempt::getId)
                .containsExactly(second.getId(), first.getId());
        assertThat(attemptRepository.findByUserIdAndSubmittedAtIsNotNull(student.getId()))
                .extracting(MockTestAttempt::getId)
                .containsExactly(first.getId());
        assertThat(attemptRepository.countByMockTestId(mockTest.getId())).isEqualTo(3);
    }

    // ===== 시험 화면 이탈 기록 =====

    @Test
    @DisplayName("응시 기록을 저장하면 이탈 횟수(LEAVE_COUNT)는 0으로 저장된다")
    void leaveCountStartsAtZero() {
        Long id = attemptRepository.save(createAttempt(student)).getId();
        em.flush();
        em.clear();

        assertThat(attemptRepository.findById(id).orElseThrow().getLeaveCount()).isZero();
        assertThat(attemptRepository.findLeaveCountById(id)).isZero();
    }

    @Test
    @DisplayName("이탈 횟수는 UPDATE 한 번으로 DB 에서 1씩 늘고, 제출한 응시는 늘지 않는다 (바뀐 행 0)")
    void increaseLeaveCount() {
        MockTestAttempt inProgress = attemptRepository.save(createAttempt(student));
        MockTestAttempt submitted = createAttempt(student);
        submitted.submit(LocalDateTime.now());
        attemptRepository.save(submitted);
        em.flush();

        assertThat(attemptRepository.increaseLeaveCount(inProgress.getId())).isEqualTo(1);
        assertThat(attemptRepository.increaseLeaveCount(inProgress.getId())).isEqualTo(1);
        assertThat(attemptRepository.increaseLeaveCount(submitted.getId())).isZero();

        assertThat(attemptRepository.findLeaveCountById(inProgress.getId())).isEqualTo(2);
        assertThat(attemptRepository.findLeaveCountById(submitted.getId())).isZero();
    }

    @Test
    @DisplayName("제출할 때 응시 기록을 UPDATE 해도, 그 사이에 늘어난 이탈 횟수를 덮어쓰지 않는다")
    void submitKeepsLeaveCount() {
        Long id = attemptRepository.saveAndFlush(createAttempt(student)).getId();
        em.clear();
        MockTestAttempt loaded = attemptRepository.findById(id).orElseThrow(); // 이탈 횟수 0 일 때 읽어 둔 응시

        // 다른 요청이 이탈 횟수를 늘린다 (UPDATE 문만 실행, 읽어 둔 응시 객체는 그대로 0)
        em.getEntityManager().createQuery("update MockTestAttempt a set a.leaveCount = a.leaveCount + 1 where a.id = :id")
                .setParameter("id", id)
                .executeUpdate();

        loaded.submit(LocalDateTime.now()); // 제출 → 변경 감지로 UPDATE
        em.flush();
        em.clear();

        assertThat(attemptRepository.findById(id).orElseThrow().getLeaveCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("응시 기록이 있는 모의고사는 DB 에서도 삭제할 수 없다 (외래키 제약조건)")
    void cannotDeleteMockTestWithAttempts() {
        attemptRepository.saveAndFlush(createAttempt(student));
        em.clear(); // 1차 캐시를 비워서 DB 의 외래키 제약조건이 삭제를 막는지 확인

        assertThatThrownBy(() -> {
            mockTestRepository.deleteById(mockTest.getId());
            mockTestRepository.flush();
        }).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("FK_MOCK_TEST_ATTEMPTS_MOCK_TEST");
    }
}
