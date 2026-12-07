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
import com.transfermath.entity.User;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;

/**
 * WrongAnswerRepository 테스트.
 * 실제 Oracle DB를 사용하고, 테스트가 끝나면 자동으로 롤백된다. (UserRepositoryTest 설명 참고)
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class WrongAnswerRepositoryTest {

    @Autowired
    private WrongAnswerRepository wrongAnswerRepository;

    @Autowired
    private TestEntityManager em;

    private User student;
    private User otherStudent;
    private Problem problem1;
    private Problem problem2;

    // 각 테스트 전에 회원 2명, 문제 2개를 저장해 둔다
    @BeforeEach
    void setUp() {
        student = em.persist(createUser("junit_wrong01"));
        otherStudent = em.persist(createUser("junit_wrong02"));
        problem1 = em.persist(createProblem("junit 오답 문제1"));
        problem2 = em.persist(createProblem("junit 오답 문제2"));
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
                .content("$\\lim_{x \\to 0} \\frac{\\sin x}{x}$ 의 값을 구하시오.")
                .subject(MathSubject.CALCULUS)
                .difficulty(Difficulty.MEDIUM)
                .type(ProblemType.SHORT_ANSWER)
                .answer("1")
                .build();
    }

    private WrongAnswer createWrongAnswer(User user, Problem problem) {
        return WrongAnswer.builder().user(user).problem(problem).build();
    }

    @Test
    @DisplayName("처음 틀린 문제를 저장하면 틀린 횟수 1, 복습 전 상태로 저장된다")
    void saveAndFind() {
        WrongAnswer saved = wrongAnswerRepository.save(createWrongAnswer(student, problem1));
        em.flush(); // INSERT SQL 실행
        em.clear(); // 1차 캐시를 비워서 아래 조회가 실제 DB에서 SELECT 하도록 함

        WrongAnswer found = wrongAnswerRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getWrongCount()).isEqualTo(1);
        assertThat(found.isReviewed()).isFalse();
        assertThat(found.getMemo()).isNull();
        assertThat(found.getCreatedAt()).isNotNull(); // 처음 틀린 시각
        assertThat(found.getUser().getLoginId()).isEqualTo("junit_wrong01");
        assertThat(found.getProblem().getTitle()).isEqualTo("junit 오답 문제1");
    }

    @Test
    @DisplayName("같은 회원이 같은 문제로 오답노트를 두 번 만들 수 없다 (UNIQUE 제약조건)")
    void duplicateUserAndProblemFails() {
        wrongAnswerRepository.saveAndFlush(createWrongAnswer(student, problem1));

        assertThatThrownBy(() -> wrongAnswerRepository.saveAndFlush(createWrongAnswer(student, problem1)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("UK_WRONG_ANSWERS_USER_PROBLEM");
    }

    @Test
    @DisplayName("메모 수정과 복습 완료 표시는 save() 없이도 DB에 반영된다 (변경 감지)")
    void updateMemoAndMarkAsReviewed() {
        Long id = wrongAnswerRepository.save(createWrongAnswer(student, problem1)).getId();
        em.flush();
        em.clear();

        WrongAnswer wrongAnswer = wrongAnswerRepository.findById(id).orElseThrow();
        wrongAnswer.updateMemo("sin x / x 극한 공식을 잊어버림");
        wrongAnswer.markAsReviewed();
        em.flush(); // save()를 다시 호출하지 않아도 변경된 값으로 UPDATE SQL이 실행된다
        em.clear();

        WrongAnswer found = wrongAnswerRepository.findById(id).orElseThrow();
        assertThat(found.getMemo()).isEqualTo("sin x / x 극한 공식을 잊어버림");
        assertThat(found.isReviewed()).isTrue();
    }

    @Test
    @DisplayName("복습한 문제를 다시 틀리면 틀린 횟수가 늘고 복습 완료가 해제된다")
    void increaseWrongCount() {
        Long id = wrongAnswerRepository.save(createWrongAnswer(student, problem1)).getId();
        em.flush();
        em.clear();

        WrongAnswer wrongAnswer = wrongAnswerRepository.findByUserIdAndProblemId(student.getId(), problem1.getId())
                .orElseThrow();
        wrongAnswer.markAsReviewed();
        wrongAnswer.increaseWrongCount(); // 복습 후 다시 틀림
        em.flush();
        em.clear();

        WrongAnswer found = wrongAnswerRepository.findById(id).orElseThrow();
        assertThat(found.getWrongCount()).isEqualTo(2);
        assertThat(found.isReviewed()).isFalse();
    }

    @Test
    @DisplayName("회원의 오답노트 전체 / 복습 안 한 문제만 조회할 수 있고, 다른 회원의 오답은 포함되지 않는다")
    void findByUserId() {
        WrongAnswer first = wrongAnswerRepository.save(createWrongAnswer(student, problem1));
        WrongAnswer second = wrongAnswerRepository.save(createWrongAnswer(student, problem2));
        wrongAnswerRepository.save(createWrongAnswer(otherStudent, problem1));
        first.markAsReviewed(); // problem1 은 복습 완료
        em.flush();
        em.clear();

        List<WrongAnswer> all = wrongAnswerRepository.findByUserIdOrderByIdDesc(student.getId());
        List<WrongAnswer> notReviewed = wrongAnswerRepository.findByUserIdAndReviewedFalseOrderByIdDesc(student.getId());

        assertThat(all).extracting(WrongAnswer::getId).containsExactly(second.getId(), first.getId());
        assertThat(notReviewed).extracting(WrongAnswer::getId).containsExactly(second.getId());
        assertThat(wrongAnswerRepository.findByUserIdAndProblemId(student.getId(), problem2.getId())).isPresent();
        assertThat(wrongAnswerRepository.findByUserIdAndProblemId(otherStudent.getId(), problem2.getId())).isEmpty();
    }
}
