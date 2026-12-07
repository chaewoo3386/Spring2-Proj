package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.WrongAnswerFilter;
import com.transfermath.dto.WrongAnswerListView;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.repository.WrongAnswerRepository;

import jakarta.persistence.EntityManager;

/**
 * 오답노트 과목별 목록 테스트 (과목·상태로 거르기, 버튼 옆 개수, 링크).
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class WrongAnswerSubjectServiceTest {

    @Autowired
    private WrongAnswerService wrongAnswerService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private WrongAnswerRepository wrongAnswerRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private WrongAnswer calculus1;   // 미적분, 복습 전
    private WrongAnswer calculus2;   // 미적분, 복습 완료
    private WrongAnswer linear;      // 선형대수, 복습 전

    @BeforeEach
    void setUp() {
        student = userRepository.save(User.builder().loginId("junit_subj01").password("x").name("과목학생")
                .email("junit_subj01@test.com").build());
        User other = userRepository.save(User.builder().loginId("junit_subj02").password("x").name("다른학생")
                .email("junit_subj02@test.com").build());
        calculus1 = note(student, problem("junit 과목 미적분1", MathSubject.CALCULUS));
        calculus2 = note(student, problem("junit 과목 미적분2", MathSubject.CALCULUS));
        calculus2.markAsReviewed();
        linear = note(student, problem("junit 과목 선형대수", MathSubject.LINEAR_ALGEBRA));
        note(other, problem("junit 과목 다른 학생", MathSubject.CALCULUS)); // 개수에 섞이면 안 된다
        em.flush();
        em.clear();
    }

    private Problem problem(String title, MathSubject subject) {
        return problemRepository.save(Problem.builder()
                .title(title).content("문제 본문").subject(subject).difficulty(Difficulty.EASY)
                .type(ProblemType.SHORT_ANSWER).answer("1").build());
    }

    private WrongAnswer note(User user, Problem problem) {
        return wrongAnswerRepository.save(WrongAnswer.builder().user(user).problem(problem).build());
    }

    @Test
    @DisplayName("과목을 고르면 그 과목의 오답만 보이고, 상태 버튼 개수는 그 과목 안에서 센다")
    void subjectAndStatus() {
        WrongAnswerListView calc = wrongAnswerService.findList(student.getId(), new WrongAnswerFilter(MathSubject.CALCULUS, true));
        assertThat(calc.getWrongAnswers()).extracting(WrongAnswer::getId).containsExactly(calculus2.getId(), calculus1.getId());
        assertThat(calc.getTotalCount()).isEqualTo(2);
        assertThat(calc.getNotReviewedCount()).isEqualTo(1);

        // 복습할 문제 + 미적분: 복습 전인 미적분1 만
        WrongAnswerListView review = wrongAnswerService.findList(student.getId(), new WrongAnswerFilter(MathSubject.CALCULUS, false));
        assertThat(review.getWrongAnswers()).extracting(WrongAnswer::getId).containsExactly(calculus1.getId());

        // 아직 틀린 문제가 없는 과목
        WrongAnswerListView empty = wrongAnswerService.findList(student.getId(), new WrongAnswerFilter(MathSubject.ENGINEERING_MATH, true));
        assertThat(empty.getWrongAnswers()).isEmpty();
        assertThat(empty.getTotalCount()).isZero();
    }

    @Test
    @DisplayName("과목 버튼 개수는 지금 고른 상태로 세고, 4과목이 모두 들어 있다")
    void subjectCounts() {
        WrongAnswerListView review = wrongAnswerService.findList(student.getId(), new WrongAnswerFilter(null, false));
        assertThat(review.getWrongAnswers()).extracting(WrongAnswer::getId).containsExactly(linear.getId(), calculus1.getId());
        assertThat(review.getSubjectTotal()).isEqualTo(2);
        assertThat(review.getSubjectCounts()).hasSize(MathSubject.values().length)
                .containsEntry(MathSubject.CALCULUS, 1L).containsEntry(MathSubject.MULTIVARIABLE_CALCULUS, 0L)
                .containsEntry(MathSubject.LINEAR_ALGEBRA, 1L).containsEntry(MathSubject.ENGINEERING_MATH, 0L);

        WrongAnswerListView all = wrongAnswerService.findList(student.getId(), new WrongAnswerFilter(null, true));
        assertThat(all.getSubjectTotal()).isEqualTo(3);
        assertThat(all.getSubjectCounts()).containsEntry(MathSubject.CALCULUS, 2L);
        assertThat(all.getTotalCount()).isEqualTo(3);
        assertThat(all.getNotReviewedCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("링크는 다른 조건을 그대로 두고 하나만 바꾼다")
    void links() {
        WrongAnswerFilter filter = new WrongAnswerFilter(MathSubject.CALCULUS, true);
        assertThat(filter.link()).isEqualTo("/wrong-answers?subject=CALCULUS&all=true");
        assertThat(filter.withAll(false)).isEqualTo("/wrong-answers?subject=CALCULUS");
        assertThat(filter.withSubject(null)).isEqualTo("/wrong-answers?all=true");
        assertThat(filter.withSubject(MathSubject.LINEAR_ALGEBRA)).isEqualTo("/wrong-answers?subject=LINEAR_ALGEBRA&all=true");
        assertThat(new WrongAnswerFilter(null, false).link()).isEqualTo("/wrong-answers");
    }
}
