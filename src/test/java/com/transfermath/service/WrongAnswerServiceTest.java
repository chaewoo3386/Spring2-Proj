package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * WrongAnswerService(오답노트) 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class WrongAnswerServiceTest {

    @Autowired
    private WrongAnswerService wrongAnswerService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private User otherStudent;
    private Problem problem1;
    private Problem problem2;

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_note01"));
        otherStudent = userRepository.save(createUser("junit_note02"));
        problem1 = problemRepository.save(createProblem("junit 오답노트 문제1"));
        problem2 = problemRepository.save(createProblem("junit 오답노트 문제2"));
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("테스트학생")
                .email(loginId + "@test.com").build();
    }

    private Problem createProblem(String title) {
        return Problem.builder()
                .title(title).content("$\\int_0^1 x^2\\,dx$ 의 값을 구하시오.")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1/3").build();
    }

    // DB 에 반영한 뒤 다시 조회 (1차 캐시가 아닌 실제 DB 값 확인)
    private WrongAnswer reload(User user, Problem problem) {
        em.flush();
        em.clear();
        return wrongAnswerService.findByUserAndProblem(user.getId(), problem.getId()).orElseThrow();
    }

    // ===== 채점 결과 반영 (record) =====

    @Test
    @DisplayName("처음 틀리면 오답노트에 추가된다 (틀린 횟수 1, 복습 전)")
    void recordFirstWrong() {
        wrongAnswerService.record(student, problem1, false);

        WrongAnswer wrongAnswer = reload(student, problem1);
        assertThat(wrongAnswer.getWrongCount()).isEqualTo(1);
        assertThat(wrongAnswer.isReviewed()).isFalse();
    }

    @Test
    @DisplayName("같은 문제를 또 틀리면 새로 추가되지 않고 틀린 횟수가 늘어난다")
    void recordWrongTwice() {
        wrongAnswerService.record(student, problem1, false);
        wrongAnswerService.record(student, problem1, false);

        assertThat(reload(student, problem1).getWrongCount()).isEqualTo(2);
        assertThat(wrongAnswerService.countAll(student.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("오답노트에 있는 문제를 맞히면 자동으로 복습 완료가 된다")
    void recordCorrectMarksReviewed() {
        wrongAnswerService.record(student, problem1, false);
        wrongAnswerService.record(student, problem1, true);

        assertThat(reload(student, problem1).isReviewed()).isTrue();
    }

    @Test
    @DisplayName("처음부터 맞힌 문제는 오답노트에 추가되지 않는다")
    void recordCorrectWithoutWrong() {
        wrongAnswerService.record(student, problem1, true);

        assertThat(wrongAnswerService.findByUserAndProblem(student.getId(), problem1.getId())).isEmpty();
    }

    @Test
    @DisplayName("복습 완료한 문제를 다시 틀리면 틀린 횟수가 늘고 다시 복습 전이 된다")
    void recordWrongAfterReviewed() {
        wrongAnswerService.record(student, problem1, false);
        wrongAnswerService.record(student, problem1, true);  // 복습 완료
        wrongAnswerService.record(student, problem1, false); // 다시 틀림

        WrongAnswer wrongAnswer = reload(student, problem1);
        assertThat(wrongAnswer.getWrongCount()).isEqualTo(2);
        assertThat(wrongAnswer.isReviewed()).isFalse();
    }

    // ===== 목록 / 조회 =====

    @Test
    @DisplayName("목록: 기본은 복습할 문제만, all=true 면 전체. 다른 회원의 오답은 포함되지 않는다")
    void findListAndCounts() {
        wrongAnswerService.record(student, problem1, false);
        wrongAnswerService.record(student, problem2, false);
        wrongAnswerService.record(student, problem1, true);       // problem1 은 복습 완료
        wrongAnswerService.record(otherStudent, problem2, false); // 다른 회원
        em.flush();
        em.clear();

        assertThat(wrongAnswerService.findList(student.getId(), false))
                .extracting(w -> w.getProblem().getTitle())
                .containsExactly("junit 오답노트 문제2");
        assertThat(wrongAnswerService.findList(student.getId(), true))
                .extracting(w -> w.getProblem().getTitle())
                .containsExactly("junit 오답노트 문제2", "junit 오답노트 문제1"); // 최근 추가 순
        assertThat(wrongAnswerService.countAll(student.getId())).isEqualTo(2);
        assertThat(wrongAnswerService.countNotReviewed(student.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 회원의 오답노트나 없는 번호는 조회할 수 없다")
    void findOneOfOtherUser() {
        wrongAnswerService.record(student, problem1, false);
        Long id = reload(student, problem1).getId();

        assertThatThrownBy(() -> wrongAnswerService.findOne(id, otherStudent.getId()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> wrongAnswerService.findOne(-1L, student.getId()))
                .isInstanceOf(NotFoundException.class);
    }

    // ===== 메모 / 복습 완료 =====

    @Test
    @DisplayName("메모는 앞뒤 공백을 지우고 저장하고, 비워서 저장하면 지워진다")
    void updateMemo() {
        wrongAnswerService.record(student, problem1, false);
        Long id = reload(student, problem1).getId();

        wrongAnswerService.updateMemo(id, student.getId(), "  적분 구간을 잘못 봄  ");
        assertThat(reload(student, problem1).getMemo()).isEqualTo("적분 구간을 잘못 봄");

        wrongAnswerService.updateMemo(id, student.getId(), "   ");
        assertThat(reload(student, problem1).getMemo()).isNull();
    }

    @Test
    @DisplayName("복습 완료로 표시할 수 있고, 다른 회원은 표시할 수 없다")
    void markAsReviewed() {
        wrongAnswerService.record(student, problem1, false);
        Long id = reload(student, problem1).getId();

        assertThatThrownBy(() -> wrongAnswerService.markAsReviewed(id, otherStudent.getId()))
                .isInstanceOf(NotFoundException.class);

        wrongAnswerService.markAsReviewed(id, student.getId());
        assertThat(reload(student, problem1).isReviewed()).isTrue();
    }
}
