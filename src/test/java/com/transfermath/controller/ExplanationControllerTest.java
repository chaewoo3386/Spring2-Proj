package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.TestLogin;
import com.transfermath.dto.LoginUser;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;

/**
 * 해설 모음 / 해설 화면 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExplanationControllerTest {

    private static final String EXPLANATION = "junit-해설-푼-뒤에만";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    private MockHttpSession session;
    private Problem calculus;      // 미적분 객관식, 정답 "2"
    private Problem linearAlgebra; // 선형대수 객관식, 정답 "4"

    @BeforeEach
    void setUp() {
        session = loginSession(userRepository.save(createUser("junit_explain_web01")));

        calculus = problemRepository.save(Problem.builder()
                .title("junit 해설 미적분").content("$\\int_0^1 x^2\\,dx$ 의 값은?")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("1/2").choice2("1/3").choice3("1/4").choice4("1").answer("2")
                .explanation(EXPLANATION).build());
        linearAlgebra = problemRepository.save(Problem.builder()
                .title("junit 해설 선형대수").content("행렬식의 값은?")
                .subject(MathSubject.LINEAR_ALGEBRA).difficulty(Difficulty.MEDIUM).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("1").choice2("2").choice3("3").choice4("4").choice5("5").answer("4")
                .explanation("junit 선형대수 해설").build());
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("테스트학생")
                .email(loginId + "@test.com").build();
    }

    private MockHttpSession loginSession(User user) {
        MockHttpSession loginSession = new MockHttpSession();
        TestLogin.login(loginSession, LoginUser.from(user));
        return loginSession;
    }

    private void submit(MockHttpSession userSession, Long problemId, String answer) throws Exception {
        mockMvc.perform(post("/problems/" + problemId + "/solve").with(csrf())
                        .session(userSession).param("answer", answer))
                .andExpect(status().is3xxRedirection());
    }

    @SuppressWarnings("unchecked")
    private Page<Problem> listPage(String... subject) throws Exception {
        var request = get("/explanations").session(session);
        if (subject.length > 0) {
            request.param("subject", subject[0]);
        }
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(view().name("explanation/list"))
                .andReturn();
        return (Page<Problem>) result.getModelAndView().getModel().get("problemPage");
    }

    // ===== 해설 모음 =====

    @Test
    @DisplayName("로그인하지 않으면 해설 모음과 해설 화면에 접근할 수 없다")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/explanations"))
                .andExpect(redirectedUrlPattern("**/login"));
        mockMvc.perform(get("/explanations/" + calculus.getId()))
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("푼 문제가 없으면 해설 모음이 비어 있고 안내 문구가 나온다")
    void emptyList() throws Exception {
        assertThat(listPage().getTotalElements()).isZero();

        mockMvc.perform(get("/explanations").session(session))
                .andExpect(content().string(containsString("아직 푼 문제가 없습니다.")));
    }

    @Test
    @DisplayName("해설 모음이 여러 페이지면 과목을 유지한 페이지 번호가 나온다 (한 묶음 안이면 이전/다음은 없다)")
    void listPagination() throws Exception {
        for (int i = 1; i <= 11; i++) { // 한 페이지 10개 → 11개면 2페이지
            Problem problem = problemRepository.save(Problem.builder()
                    .title("junit 해설 페이지 " + i).content("내용")
                    .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                    .answer("0").build());
            submit(session, problem.getId(), "0");
        }

        mockMvc.perform(get("/explanations").param("subject", "CALCULUS").session(session))
                .andExpect(content().string(containsString("href=\"/explanations?subject=CALCULUS&amp;page=1\">2</a>")))
                .andExpect(content().string(not(containsString(">이전</a>"))))
                .andExpect(content().string(not(containsString(">다음</a>"))));
    }

    @Test
    @DisplayName("페이지 번호가 아주 커도 오류 없이 해설 모음이 나온다")
    void listVeryLargePage() throws Exception {
        mockMvc.perform(get("/explanations").param("page", "2147483647").session(session))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("해설 모음에는 내가 푼 문제만 나오고, 여러 번 풀어도 한 번만 나온다")
    @SuppressWarnings("unchecked")
    void listShowsSolvedProblemsOnce() throws Exception {
        submit(session, calculus.getId(), "1"); // 오답
        submit(session, calculus.getId(), "2"); // 정답

        Page<Problem> page = listPage();
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent()).extracting(Problem::getId).containsExactly(calculus.getId());

        // 최근 결과는 마지막 풀이(정답)
        MvcResult result = mockMvc.perform(get("/explanations").session(session)).andReturn();
        Map<Long, Boolean> results = (Map<Long, Boolean>) result.getModelAndView().getModel().get("results");
        assertThat(results).containsEntry(calculus.getId(), true);
    }

    @Test
    @DisplayName("다른 회원이 푼 문제는 내 해설 모음에 나오지 않는다")
    void otherUsersSolveIsNotShown() throws Exception {
        MockHttpSession otherSession = loginSession(userRepository.save(createUser("junit_explain_web02")));
        submit(otherSession, linearAlgebra.getId(), "4");

        assertThat(listPage().getTotalElements()).isZero();
    }

    @Test
    @DisplayName("과목을 선택하면 그 과목에서 푼 문제만 나온다")
    void listBySubject() throws Exception {
        submit(session, calculus.getId(), "2");
        submit(session, linearAlgebra.getId(), "1");

        assertThat(listPage("LINEAR_ALGEBRA").getContent()).extracting(Problem::getId)
                .containsExactly(linearAlgebra.getId());
        assertThat(listPage().getContent()).extracting(Problem::getId)
                .containsExactlyInAnyOrder(calculus.getId(), linearAlgebra.getId());
    }

    // ===== 해설 화면 =====

    @Test
    @DisplayName("풀지 않은 문제의 해설을 열면 문제 풀기 화면으로 이동하고 안내 메시지가 나온다")
    void detailBeforeSolving() throws Exception {
        mockMvc.perform(get("/explanations/" + calculus.getId()).session(session))
                .andExpect(redirectedUrl("/problems/" + calculus.getId()))
                .andExpect(flash().attribute("errorMessage", "문제를 먼저 풀어야 해설을 볼 수 있습니다."));

        // 문제 풀기 화면은 redirect 로 전달된 메시지를 보여준다
        mockMvc.perform(get("/problems/" + calculus.getId()).session(session)
                        .flashAttr("errorMessage", "문제를 먼저 풀어야 해설을 볼 수 있습니다."))
                .andExpect(content().string(containsString("문제를 먼저 풀어야 해설을 볼 수 있습니다.")))
                .andExpect(content().string(not(containsString(EXPLANATION))));
    }

    @Test
    @DisplayName("문제를 풀면 (틀려도) 해설 화면에서 정답, 해설, 내 풀이 기록을 볼 수 있다")
    void detailAfterSolving() throws Exception {
        submit(session, calculus.getId(), "3"); // 오답

        mockMvc.perform(get("/explanations/" + calculus.getId()).session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("explanation/detail"))
                .andExpect(content().string(containsString("class=\"answer\">2번<"))) // 정답
                .andExpect(content().string(containsString("correct-choice")))       // 정답 보기 강조
                .andExpect(content().string(containsString(EXPLANATION)))
                .andExpect(content().string(containsString("<td class=\"long-text\">3번</td>"))); // 내가 제출한 답
    }

    @Test
    @DisplayName("다른 회원이 푼 문제라도 내가 풀지 않았으면 해설을 볼 수 없다")
    void detailSolvedOnlyByOtherUser() throws Exception {
        MockHttpSession otherSession = loginSession(userRepository.save(createUser("junit_explain_web03")));
        submit(otherSession, calculus.getId(), "2");

        mockMvc.perform(get("/explanations/" + calculus.getId()).session(session))
                .andExpect(redirectedUrl("/problems/" + calculus.getId()));
    }

    @Test
    @DisplayName("없는 문제 번호는 404 가 된다")
    void detailNotFound() throws Exception {
        mockMvc.perform(get("/explanations/-1").session(session))
                .andExpect(status().isNotFound());
    }
}
