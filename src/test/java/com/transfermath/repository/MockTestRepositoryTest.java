package com.transfermath.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestProblem;
import com.transfermath.entity.Problem;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;

/**
 * MockTestRepository 테스트.
 * 실제 Oracle DB를 사용하고, 테스트가 끝나면 자동으로 롤백된다. (UserRepositoryTest 설명 참고)
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class MockTestRepositoryTest {

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private TestEntityManager em;

    private Problem problem1;
    private Problem problem2;
    private Problem problem3;

    // 각 테스트 전에 문제 3개를 저장해 둔다
    @BeforeEach
    void setUp() {
        problem1 = em.persist(createProblem("junit 모의고사 문제1"));
        problem2 = em.persist(createProblem("junit 모의고사 문제2"));
        problem3 = em.persist(createProblem("junit 모의고사 문제3"));
    }

    private Problem createProblem(String title) {
        return Problem.builder()
                .title(title)
                .content("$\\int_0^{\\pi} \\sin x\\,dx$ 의 값을 구하시오.")
                .subject(MathSubject.CALCULUS)
                .difficulty(Difficulty.MEDIUM)
                .type(ProblemType.SHORT_ANSWER)
                .answer("2")
                .build();
    }

    private MockTest createMockTest(String title) {
        return MockTest.builder()
                .title(title)
                .description("junit 테스트용 모의고사")
                .timeLimitMinutes(60)
                .build();
    }

    @Test
    @DisplayName("시험지만 저장하면 문항도 함께 저장되고, 조회 시 문항 번호 순으로 정렬된다")
    void saveWithProblems() {
        MockTest mockTest = createMockTest("junit 모의고사 1회");
        mockTest.addProblem(problem3, 3, 4); // 일부러 번호 순서를 섞어서 추가
        mockTest.addProblem(problem1, 1, 2);
        mockTest.addProblem(problem2, 2, 3);

        Long id = mockTestRepository.save(mockTest).getId(); // MockTestProblem은 cascade로 함께 저장됨
        em.flush();
        em.clear();

        MockTest found = mockTestRepository.findById(id).orElseThrow();

        assertThat(found.getTitle()).isEqualTo("junit 모의고사 1회");
        assertThat(found.getTimeLimitMinutes()).isEqualTo(60);
        assertThat(found.getProblems()).extracting(MockTestProblem::getProblemNumber)
                .containsExactly(1, 2, 3);
        assertThat(found.getProblems()).extracting(p -> p.getProblem().getTitle())
                .containsExactly("junit 모의고사 문제1", "junit 모의고사 문제2", "junit 모의고사 문제3");
        assertThat(found.getTotalPoints()).isEqualTo(9); // 2 + 3 + 4
    }

    @Test
    @DisplayName("한 모의고사 안에서 문항 번호가 중복되면 저장할 수 없다")
    void duplicateProblemNumberFails() {
        MockTest mockTest = createMockTest("junit 번호 중복");
        mockTest.addProblem(problem1, 1, 2);
        mockTest.addProblem(problem2, 1, 2); // 같은 1번

        assertThatThrownBy(() -> mockTestRepository.saveAndFlush(mockTest))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("UK_MOCK_TEST_PROBLEMS_NUMBER");
    }

    @Test
    @DisplayName("한 모의고사에 같은 문제를 두 번 넣을 수 없다")
    void duplicateProblemFails() {
        MockTest mockTest = createMockTest("junit 문제 중복");
        mockTest.addProblem(problem1, 1, 2);
        mockTest.addProblem(problem1, 2, 2); // 같은 문제

        assertThatThrownBy(() -> mockTestRepository.saveAndFlush(mockTest))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("UK_MOCK_TEST_PROBLEMS_PROBLEM");
    }

    @Test
    @DisplayName("모의고사를 삭제하면 문항 구성도 함께 삭제되지만, 문제(Problem)는 남아 있다")
    void deleteMockTestRemovesItsProblems() {
        MockTest mockTest = createMockTest("junit 삭제 테스트");
        mockTest.addProblem(problem1, 1, 2);
        mockTest.addProblem(problem2, 2, 2);
        mockTestRepository.saveAndFlush(mockTest);
        List<Long> itemIds = mockTest.getProblems().stream().map(MockTestProblem::getId).toList();
        em.clear();

        mockTestRepository.deleteById(mockTest.getId());
        mockTestRepository.flush();
        em.clear();

        assertThat(em.find(MockTest.class, mockTest.getId())).isNull();
        assertThat(itemIds).allMatch(itemId -> em.find(MockTestProblem.class, itemId) == null);
        assertThat(em.find(Problem.class, problem1.getId())).isNotNull();
    }

    @Test
    @DisplayName("모의고사 목록을 최신 순으로 조회할 수 있다")
    void findAllByOrderByIdDesc() {
        MockTest first = mockTestRepository.save(createMockTest("junit 1회"));
        MockTest second = mockTestRepository.save(createMockTest("junit 2회"));
        em.flush();
        em.clear();

        List<MockTest> result = mockTestRepository.findAllByOrderByIdDesc();

        assertThat(result).extracting(MockTest::getId)
                .containsSubsequence(second.getId(), first.getId());
    }

    @Test
    @DisplayName("시험지를 조회할 때 문항과 문제 내용을 한 번에 가져오고, 문항 번호 순으로 정렬된다")
    void findWithProblemsById() {
        MockTest mockTest = createMockTest("junit 한 번에 조회");
        mockTest.addProblem(problem3, 3, 4); // 일부러 번호 순서를 섞어서 추가
        mockTest.addProblem(problem1, 1, 2);
        mockTest.addProblem(problem2, 2, 3);
        Long id = mockTestRepository.save(mockTest).getId();
        em.flush();
        em.clear();

        MockTest found = mockTestRepository.findWithProblemsById(id).orElseThrow();

        // 조회 직후 이미 문항 목록과 각 문제가 채워져 있다 (나중에 사용할 때 SELECT 가 추가로 실행되지 않음)
        assertThat(Hibernate.isInitialized(found.getProblems())).isTrue();
        assertThat(found.getProblems()).allMatch(item -> Hibernate.isInitialized(item.getProblem()));
        assertThat(found.getProblems()).extracting(MockTestProblem::getProblemNumber)
                .containsExactly(1, 2, 3);
        assertThat(found.getProblems()).extracting(p -> p.getProblem().getTitle())
                .containsExactly("junit 모의고사 문제1", "junit 모의고사 문제2", "junit 모의고사 문제3");
    }
}
