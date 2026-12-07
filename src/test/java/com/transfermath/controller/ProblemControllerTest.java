package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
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
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;

/**
 * 학생 문제풀이 화면/요청 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProblemControllerTest {

    // 해설은 해설 화면에서만 보여야 한다 (문제 풀기 화면, 결과 화면에 나오면 안 됨)
    private static final String SECRET_EXPLANATION = "junit-해설-해설화면에서만";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    private User student;
    private MockHttpSession session;
    private Problem multipleChoice; // 미적분 객관식, 정답 "2"
    private Problem linearAlgebra;  // 선형대수 주관식, 정답 "3"

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_solver_web01"));
        session = loginSession(student);

        multipleChoice = problemRepository.save(Problem.builder()
                .title("junit 정적분 객관식").content("$\\int_0^1 x^2\\,dx$ 의 값은?")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("1/2").choice2("1/3").choice3("1/4").choice4("1").answer("2")
                .explanation(SECRET_EXPLANATION).build());
        linearAlgebra = problemRepository.save(Problem.builder()
                .title("junit 행렬의 계수").content("행렬 A 의 rank 를 구하시오.")
                .subject(MathSubject.LINEAR_ALGEBRA).difficulty(Difficulty.MEDIUM).type(ProblemType.SHORT_ANSWER)
                .answer("3").build());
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

    // 답을 제출하고, redirect 주소(/problems/results/{id})에서 풀이 기록 번호를 꺼낸다
    private Long submit(Long problemId, String answer) throws Exception {
        MvcResult result = mockMvc.perform(post("/problems/" + problemId + "/solve").with(csrf())
                        .session(session).param("answer", answer))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        return Long.valueOf(result.getResponse().getRedirectedUrl().substring("/problems/results/".length()));
    }

    // ===== 목록 =====

    @Test
    @DisplayName("로그인하지 않으면 문제 목록에 접근할 수 없다")
    void listRequiresLogin() throws Exception {
        mockMvc.perform(get("/problems"))
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("과목을 선택하면 그 과목의 문제만 보이고, 문제 수 앞에 과목 이름이 나온다")
    @SuppressWarnings("unchecked")
    void listBySubject() throws Exception {
        MvcResult result = mockMvc.perform(get("/problems").param("subject", "LINEAR_ALGEBRA").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("problem/list"))
                .andExpect(content().string(containsString("<span>선형대수</span>"))) // "선형대수 N문제"
                .andReturn();

        Page<Problem> page = (Page<Problem>) result.getModelAndView().getModel().get("problemPage");
        assertThat(page.getContent()).extracting(Problem::getId).contains(linearAlgebra.getId());
        assertThat(page.getContent()).allMatch(p -> p.getSubject() == MathSubject.LINEAR_ALGEBRA);
    }

    @Test
    @DisplayName("과목을 선택한 상태에서 페이지 번호를 누르면 선택한 과목이 유지된다")
    void paginationKeepsSubject() throws Exception {
        for (int i = 1; i <= 11; i++) { // 한 페이지 10개 → 11개면 2페이지가 생긴다
            problemRepository.save(Problem.builder()
                    .title("junit 페이지 테스트 " + i).content("내용")
                    .subject(MathSubject.ENGINEERING_MATH).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                    .answer("0").build());
        }

        mockMvc.perform(get("/problems").param("subject", "ENGINEERING_MATH").session(session))
                .andExpect(content().string(containsString("href=\"/problems?subject=ENGINEERING_MATH&amp;page=1\"")));
    }

    // 같은 과목의 문제를 count 개 저장한다 (페이지 번호 테스트용)
    private void saveProblems(MathSubject subject, int count) {
        for (int i = 1; i <= count; i++) {
            problemRepository.save(Problem.builder()
                    .title("junit 페이지 묶음 " + i).content("내용")
                    .subject(subject).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                    .answer("0").build());
        }
    }

    @Test
    @DisplayName("페이지 번호는 10개씩 보이고, 다음은 다음 묶음의 첫 페이지로, 이전은 앞 묶음의 끝 페이지로 간다")
    void paginationShowsTenNumbers() throws Exception {
        saveProblems(MathSubject.LINEAR_ALGEBRA, 101); // 한 페이지 10개 → 11페이지 이상

        // 1페이지: 1~10 과 다음(11페이지)이 보이고, 이전은 없다
        mockMvc.perform(get("/problems").param("subject", "LINEAR_ALGEBRA").session(session))
                .andExpect(content().string(containsString("href=\"/problems?subject=LINEAR_ALGEBRA&amp;page=9\">10</a>")))
                .andExpect(content().string(not(containsString(">11</a>"))))
                .andExpect(content().string(containsString("href=\"/problems?subject=LINEAR_ALGEBRA&amp;page=10\">다음</a>")))
                .andExpect(content().string(not(containsString(">이전</a>"))));

        // 11페이지: 11부터 보이고, 이전을 누르면 10페이지로 간다
        mockMvc.perform(get("/problems").param("subject", "LINEAR_ALGEBRA").param("page", "10").session(session))
                .andExpect(content().string(containsString("class=\"active\">11</a>")))
                .andExpect(content().string(not(containsString(">10</a>"))))
                .andExpect(content().string(containsString("href=\"/problems?subject=LINEAR_ALGEBRA&amp;page=9\">이전</a>")));
    }

    @Test
    @DisplayName("범위를 넘는 페이지 번호가 와도 마지막 묶음의 번호만 보인다")
    void paginationOutOfRange() throws Exception {
        saveProblems(MathSubject.LINEAR_ALGEBRA, 101);

        mockMvc.perform(get("/problems").param("subject", "LINEAR_ALGEBRA").param("page", "999").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">이전</a>")))
                .andExpect(content().string(not(containsString(">다음</a>"))))
                .andExpect(content().string(not(containsString(">991</a>"))));
    }

    @Test
    @DisplayName("페이지 번호가 아주 커도 오류 없이 목록 화면이 나온다 (건너뛸 행 수가 int 범위를 넘는 경우)")
    void paginationVeryLargePage() throws Exception {
        for (String page : new String[]{"214748364", "214748365", "2147483647"}) {
            mockMvc.perform(get("/problems").param("page", page).session(session))
                    .andExpect(status().isOk())
                    .andExpect(view().name("problem/list"));
        }
    }

    @Test
    @DisplayName("문제 목록에 내 최근 풀이 결과가 표시된다")
    @SuppressWarnings("unchecked")
    void listShowsLastResult() throws Exception {
        submit(multipleChoice.getId(), "2"); // 정답

        MvcResult result = mockMvc.perform(get("/problems").session(session))
                .andExpect(status().isOk())
                .andReturn();

        Map<Long, Boolean> results = (Map<Long, Boolean>) result.getModelAndView().getModel().get("results");
        assertThat(results).containsEntry(multipleChoice.getId(), true);
        assertThat(results).doesNotContainKey(linearAlgebra.getId());
    }

    // ===== 문제 풀기 =====

    @Test
    @DisplayName("문제 풀기 화면에는 보기가 나오고, 정답과 해설은 나오지 않는다")
    void solveFormHidesAnswer() throws Exception {
        mockMvc.perform(get("/problems/" + multipleChoice.getId()).session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("problem/solve"))
                .andExpect(content().string(containsString("junit 정적분 객관식")))
                .andExpect(content().string(containsString("type=\"radio\"")))
                .andExpect(content().string(not(containsString(SECRET_EXPLANATION))));
    }

    @Test
    @DisplayName("주관식 문제 풀기 화면에는 답 입력칸이 나온다")
    void solveFormShortAnswer() throws Exception {
        mockMvc.perform(get("/problems/" + linearAlgebra.getId()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("type=\"text\"")))
                .andExpect(content().string(not(containsString("type=\"radio\""))));
    }

    @Test
    @DisplayName("없는 문제 번호는 404 가 된다")
    void solveFormNotFound() throws Exception {
        mockMvc.perform(get("/problems/-1").session(session))
                .andExpect(status().isNotFound());
    }

    // ===== 제출 / 결과 =====

    @Test
    @DisplayName("정답을 제출하면 결과 화면에 정답이라고 나오고, 해설은 나오지 않고 해설 보기 버튼이 나온다")
    void submitCorrect() throws Exception {
        Long historyId = submit(multipleChoice.getId(), "2");

        mockMvc.perform(get("/problems/results/" + historyId).session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("problem/result"))
                .andExpect(content().string(containsString("정답입니다!")))
                .andExpect(content().string(containsString("<td class=\"long-text\">2번</td>"))) // 풀이 기록 표도 "2번" 처럼 번호로
                .andExpect(content().string(not(containsString(SECRET_EXPLANATION))))
                .andExpect(content().string(containsString("href=\"/explanations/" + multipleChoice.getId() + "\"")));
    }

    @Test
    @DisplayName("오답을 제출하면 결과 화면에 오답이 표시되고, 정답은 보여주지 않는다 (해설 화면에서 확인)")
    void submitWrong() throws Exception {
        Long historyId = submit(linearAlgebra.getId(), "2");

        mockMvc.perform(get("/problems/results/" + historyId).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("오답입니다.")))
                .andExpect(content().string(not(containsString("<th>정답</th>"))))
                .andExpect(content().string(containsString("정답과 해설은")))
                .andExpect(content().string(containsString("href=\"/explanations/" + linearAlgebra.getId() + "\"")));

        assertThat(solveHistoryRepository.findById(historyId).orElseThrow().isCorrect()).isFalse();
    }

    @Test
    @DisplayName("답을 비우고 제출하면 문제 풀기 화면으로 돌아오고 기록이 저장되지 않는다")
    void submitBlank() throws Exception {
        mockMvc.perform(post("/problems/" + multipleChoice.getId() + "/solve").with(csrf()).session(session).param("answer", " "))
                .andExpect(status().isOk())
                .andExpect(view().name("problem/solve"))
                .andExpect(model().attributeHasFieldErrors("solveRequest", "answer"));

        assertThat(solveHistoryRepository.findByUserIdOrderByIdDesc(student.getId())).isEmpty();
    }

    @Test
    @DisplayName("다른 회원의 풀이 결과는 볼 수 없다 (404)")
    void resultOfOtherUser() throws Exception {
        Long historyId = submit(multipleChoice.getId(), "2");
        User other = userRepository.save(createUser("junit_solver_web02"));

        mockMvc.perform(get("/problems/results/" + historyId).session(loginSession(other)))
                .andExpect(status().isNotFound());
    }
}
