package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.form.ProblemForm;
import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.exception.BusinessException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * ProblemService 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class ProblemServiceTest {

    @Autowired
    private ProblemService problemService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    @Autowired
    private EntityManager em;

    // 객관식 4지선다 문제 폼
    private ProblemForm multipleChoiceForm(String title) {
        ProblemForm form = new ProblemForm();
        form.setTitle(title);
        form.setSubject(MathSubject.CALCULUS);
        form.setDifficulty(Difficulty.EASY);
        form.setType(ProblemType.MULTIPLE_CHOICE);
        form.setContent("$\\int_0^1 x^2\\,dx$ 의 값은?");
        form.setChoice1("$\\frac{1}{2}$");
        form.setChoice2("$\\frac{1}{3}$");
        form.setChoice3("$\\frac{1}{4}$");
        form.setChoice4("$1$");
        form.setAnswer("2");
        form.setExplanation("$\\left[\\frac{x^3}{3}\\right]_0^1 = \\frac{1}{3}$");
        return form;
    }

    @Test
    @DisplayName("객관식 문제를 등록하면 입력한 보기가 저장된다")
    void createMultipleChoice() {
        Long id = problemService.create(multipleChoiceForm("junit 객관식"));

        Problem problem = problemService.findById(id);
        assertThat(problem.getTitle()).isEqualTo("junit 객관식");
        assertThat(problem.getChoices()).containsExactly("$\\frac{1}{2}$", "$\\frac{1}{3}$", "$\\frac{1}{4}$", "$1$");
        assertThat(problem.getChoice5()).isNull();
        assertThat(problem.getAnswer()).isEqualTo("2");
    }

    @Test
    @DisplayName("주관식으로 등록하면 폼에 보기를 입력했더라도 보기는 저장되지 않는다")
    void createShortAnswerDropsChoices() {
        ProblemForm form = multipleChoiceForm("junit 주관식");
        form.setType(ProblemType.SHORT_ANSWER);
        form.setAnswer("1/3");

        Long id = problemService.create(form);

        Problem problem = problemService.findById(id);
        assertThat(problem.getType()).isEqualTo(ProblemType.SHORT_ANSWER);
        assertThat(problem.getChoices()).isEmpty();
    }

    @Test
    @DisplayName("문제를 수정하면 변경 감지로 DB에 반영된다")
    void update() {
        Long id = problemService.create(multipleChoiceForm("junit 수정 전"));
        em.flush();
        em.clear();

        ProblemForm form = multipleChoiceForm("junit 수정 후");
        form.setDifficulty(Difficulty.HARD);
        form.setChoice5("$2$");
        form.setAnswer("5");
        problemService.update(id, form);
        em.flush(); // UPDATE SQL 실행
        em.clear(); // 1차 캐시를 비워서 DB에서 다시 조회

        Problem problem = problemService.findById(id);
        assertThat(problem.getTitle()).isEqualTo("junit 수정 후");
        assertThat(problem.getDifficulty()).isEqualTo(Difficulty.HARD);
        assertThat(problem.getChoices()).hasSize(5);
        assertThat(problem.getAnswer()).isEqualTo("5");
    }

    @Test
    @DisplayName("문제 목록은 최신 순으로 조회된다")
    void findPage() {
        Long first = problemService.create(multipleChoiceForm("junit 먼저 등록"));
        Long second = problemService.create(multipleChoiceForm("junit 나중 등록"));

        Page<Problem> page = problemService.findPage(0);

        assertThat(page.getContent()).extracting(Problem::getId).containsSubsequence(second, first);
        assertThat(page.getSize()).isEqualTo(10);
    }

    @Test
    @DisplayName("없는 문제 번호로 조회하면 NotFoundException 이 발생한다")
    void findByIdNotFound() {
        assertThatThrownBy(() -> problemService.findById(-1L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("사용되지 않은 문제는 삭제할 수 있다")
    void delete() {
        Long id = problemService.create(multipleChoiceForm("junit 삭제"));
        em.flush();
        em.clear();

        problemService.delete(id);

        assertThatThrownBy(() -> problemService.findById(id)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("풀이 기록이 있는 문제를 삭제하면 BusinessException 이 발생한다 (DB 외래키)")
    void deleteInUse() {
        Long problemId = problemService.create(multipleChoiceForm("junit 사용 중"));
        User user = userRepository.save(User.builder()
                .loginId("junit_problem01").password("test-password").name("테스트학생")
                .email("junit_problem01@test.com").build());
        solveHistoryRepository.save(SolveHistory.builder()
                .user(user).problem(problemService.findById(problemId))
                .submittedAnswer("2").correct(true).build());
        em.flush();
        em.clear(); // 1차 캐시를 비워야 Hibernate가 아닌 DB 외래키가 삭제를 막는 상황을 확인할 수 있다

        assertThatThrownBy(() -> problemService.delete(problemId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("삭제할 수 없습니다");
    }
}
