package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.TestLogin;
import com.transfermath.dto.LoginUser;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.repository.WrongAnswerRepository;

/**
 * 오답노트 과목별 목록 화면 테스트 (문제 풀기처럼 과목 탭으로 나눠 보기).
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WrongAnswerSubjectControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private WrongAnswerRepository wrongAnswerRepository;

    private MockHttpSession session;
    private WrongAnswer calculus;
    private WrongAnswer linear;

    @BeforeEach
    void setUp() {
        User student = userRepository.save(User.builder().loginId("junit_subjweb01").password("test-password")
                .name("과목화면학생").email("junit_subjweb01@test.com").build());
        session = new MockHttpSession();
        TestLogin.login(session, LoginUser.from(student));
        calculus = note(student, problem("junit 과목화면 미적분", MathSubject.CALCULUS));
        linear = note(student, problem("junit 과목화면 선형대수", MathSubject.LINEAR_ALGEBRA));
    }

    private Problem problem(String title, MathSubject subject) {
        return problemRepository.save(Problem.builder()
                .title(title).content("문제 본문").subject(subject).difficulty(Difficulty.EASY)
                .type(ProblemType.SHORT_ANSWER).answer("1").build());
    }

    private WrongAnswer note(User user, Problem problem) {
        return wrongAnswerRepository.save(WrongAnswer.builder().user(user).problem(problem).build());
    }

    @SuppressWarnings("unchecked")
    private List<WrongAnswer> shown(MvcResult result) {
        return (List<WrongAnswer>) result.getModelAndView().getModel().get("wrongAnswers");
    }

    @Test
    @DisplayName("목록 위에 문제 풀기와 같은 과목 탭 (전체 + 4과목)과 개수가 보이고, 분류 기능은 없다")
    void listShowsSubjectTabs() throws Exception {
        mockMvc.perform(get("/wrong-answers").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"subject-tabs\"")))
                .andExpect(content().string(containsString("전체 (2)")))
                .andExpect(content().string(containsString("미적분 (1)")))
                .andExpect(content().string(containsString("다변수 미적분 (0)")))
                .andExpect(content().string(containsString("선형대수 (1)")))
                .andExpect(content().string(containsString("공학수학 (0)")))
                .andExpect(content().string(containsString("href=\"/wrong-answers?subject=CALCULUS\"")))
                .andExpect(content().string(containsString("복습할 문제 (2)")))
                .andExpect(content().string(containsString("모든 문제 (2)")))
                .andExpect(content().string(not(containsString("분류"))));
    }

    @Test
    @DisplayName("과목 탭을 누르면 그 과목만 보이고, 복습할 문제/모든 문제 버튼은 그 과목을 유지한다")
    void subjectTab() throws Exception {
        MvcResult result = mockMvc.perform(get("/wrong-answers").param("subject", "LINEAR_ALGEBRA").session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("selectedSubject", MathSubject.LINEAR_ALGEBRA))
                .andExpect(model().attribute("totalCount", 1L))
                .andExpect(content().string(containsString("href=\"/wrong-answers?subject=LINEAR_ALGEBRA&amp;all=true\"")))
                .andExpect(content().string(containsString("junit 과목화면 선형대수")))
                .andExpect(content().string(not(containsString("junit 과목화면 미적분"))))
                .andReturn();
        assertThat(shown(result)).extracting(WrongAnswer::getId).containsExactly(linear.getId());
    }

    @Test
    @DisplayName("고른 과목에 문제가 없으면 과목 이름을 넣어 안내한다")
    void emptySubject() throws Exception {
        mockMvc.perform(get("/wrong-answers").param("subject", "ENGINEERING_MATH").session(session))
                .andExpect(content().string(containsString("공학수학 과목에 복습할 문제가 없습니다.")));
        mockMvc.perform(get("/wrong-answers").param("subject", "ENGINEERING_MATH").param("all", "true").session(session))
                .andExpect(content().string(containsString("공학수학 과목에 틀린 문제가 없습니다.")));
    }

    @Test
    @DisplayName("상세 화면에는 과목 태그가 있고 분류 고르기는 없다")
    void detailShowsSubject() throws Exception {
        mockMvc.perform(get("/wrong-answers/{id}", calculus.getId()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<span class=\"tag\">미적분</span>")))
                .andExpect(content().string(not(containsString("categoryId"))));
    }
}
