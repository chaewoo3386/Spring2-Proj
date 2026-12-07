package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.form.MockTestForm;
import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.MockTestProblem;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.exception.BusinessException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * MockTestService(모의고사 관리) 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class MockTestServiceTest {

    @Autowired
    private MockTestService mockTestService;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager em;

    private Problem calculus;
    private Problem linearAlgebra;
    private Problem engineering;

    @BeforeEach
    void setUp() {
        calculus = problemRepository.save(createProblem("junit 미적분", MathSubject.CALCULUS));
        linearAlgebra = problemRepository.save(createProblem("junit 선형대수", MathSubject.LINEAR_ALGEBRA));
        engineering = problemRepository.save(createProblem("junit 공학수학", MathSubject.ENGINEERING_MATH));
    }

    private Problem createProblem(String title, MathSubject subject) {
        return Problem.builder()
                .title(title).content("내용")
                .subject(subject).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build();
    }

    private MockTestForm createForm() {
        MockTestForm form = new MockTestForm();
        form.setTitle("junit 모의고사");
        form.setDescription("junit 설명");
        form.setTimeLimitMinutes(60);
        return form;
    }

    @Test
    @DisplayName("등록: 문항 번호를 입력한 문제만 번호 순으로 출제되고, 배점이 저장된다")
    void create() {
        MockTestForm form = createForm();
        form.getNumbers().put(engineering.getId(), 1);
        form.getPoints().put(engineering.getId(), 4);
        form.getNumbers().put(calculus.getId(), 2);
        form.getPoints().put(calculus.getId(), 6);
        form.getNumbers().put(linearAlgebra.getId(), null); // 번호를 비워 둠 → 출제 안 함
        form.getPoints().put(linearAlgebra.getId(), 5);

        Long id = mockTestService.create(form);
        em.flush();
        em.clear();

        MockTest saved = mockTestService.findWithProblems(id);
        assertThat(saved.getTitle()).isEqualTo("junit 모의고사");
        assertThat(saved.getTimeLimitMinutes()).isEqualTo(60);
        assertThat(saved.getProblems()).extracting(item -> item.getProblem().getTitle())
                .containsExactly("junit 공학수학", "junit 미적분");
        assertThat(saved.getProblems()).extracting(MockTestProblem::getPoints)
                .containsExactly(4, 6);
        assertThat(saved.getTotalPoints()).isEqualTo(10);
    }

    @Test
    @DisplayName("등록: 선택한 문제가 그사이 삭제되었으면 등록되지 않는다")
    void createWithDeletedProblem() {
        MockTestForm form = createForm();
        form.getNumbers().put(-1L, 1); // 없는 문제
        form.getPoints().put(-1L, 5);

        assertThatThrownBy(() -> mockTestService.create(form))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("문제 -1번을 찾을 수 없습니다.");
    }

    @Test
    @DisplayName("등록 화면의 문제 목록은 과목 순(미적분 → 다변수 → 선형대수 → 공학수학)으로 정렬된다")
    void findAllProblemsOrderBySubject() {
        assertThat(mockTestService.findAllProblems())
                .filteredOn(problem -> problem.getTitle().startsWith("junit"))
                .extracting(Problem::getTitle)
                .containsExactly("junit 미적분", "junit 선형대수", "junit 공학수학");
    }

    @Test
    @DisplayName("응시 기록이 없는 모의고사는 삭제할 수 있다 (문항 구성도 함께 삭제, 문제는 남음)")
    void delete() {
        MockTest mockTest = MockTest.builder().title("junit 삭제").timeLimitMinutes(30).build();
        mockTest.addProblem(calculus, 1, 5);
        Long id = mockTestRepository.save(mockTest).getId();
        em.flush();
        em.clear();

        mockTestService.delete(id);
        em.flush();
        em.clear();

        assertThat(mockTestRepository.findById(id)).isEmpty();
        assertThat(problemRepository.findById(calculus.getId())).isPresent();
    }

    @Test
    @DisplayName("응시 기록이 있는 모의고사는 삭제할 수 없다")
    void deleteWithAttempts() {
        MockTest mockTest = MockTest.builder().title("junit 응시된 모의고사").timeLimitMinutes(30).build();
        mockTest.addProblem(calculus, 1, 5);
        mockTestRepository.save(mockTest);
        User student = userRepository.save(User.builder()
                .loginId("junit_mock_svc01").password("test-password").name("테스트학생")
                .email("junit_mock_svc01@test.com").build());
        attemptRepository.save(MockTestAttempt.builder()
                .user(student).mockTest(mockTest).startedAt(LocalDateTime.now()).build());

        assertThatThrownBy(() -> mockTestService.delete(mockTest.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("응시 기록이 있는 모의고사는 삭제할 수 없습니다.");
        assertThat(mockTestService.countAttempts(mockTest.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("없는 모의고사는 조회할 수 없다")
    void notFound() {
        assertThatThrownBy(() -> mockTestService.findWithProblems(-1L))
                .isInstanceOf(NotFoundException.class);
    }
}
