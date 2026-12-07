package com.transfermath.controller.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.TestLogin;
import com.transfermath.dto.LoginUser;
import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * 관리자 문제 관리 화면/요청 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProblemAdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    @Autowired
    private EntityManager em;

    // ===== 테스트 준비용 도우미 =====

    // 실제 회원을 저장하고, 그 회원으로 로그인한 세션을 만든다 (TestLogin)
    private MockHttpSession sessionOf(UserRole role) {
        String loginId = "junit_" + role.name().toLowerCase();
        User user = userRepository.findByLoginId(loginId)
                .orElseGet(() -> userRepository.save(User.builder()
                        .loginId(loginId).password("test-password").name("테스트회원")
                        .email(loginId + "@test.com").role(role).build()));

        MockHttpSession session = new MockHttpSession();
        TestLogin.login(session, LoginUser.from(user));
        return session;
    }

    private MockHttpSession adminSession() {
        return sessionOf(UserRole.ADMIN);
    }

    // 올바른 객관식 문제 폼 값 (각 테스트에서 일부 값만 바꿔서 사용)
    private Map<String, String> validParams() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("title", "junit 정적분 계산");
        params.put("subject", "CALCULUS");
        params.put("difficulty", "EASY");
        params.put("type", "MULTIPLE_CHOICE");
        params.put("content", "$\\int_0^1 x^2\\,dx$ 의 값은?");
        params.put("choice1", "1/2");
        params.put("choice2", "1/3");
        params.put("choice3", "1/4");
        params.put("choice4", "1");
        params.put("choice5", "");
        params.put("answer", "2");
        params.put("explanation", "");
        params.put("source", "");
        return params;
    }

    // 관리자 세션으로 폼 전송 (overrides 에 넣은 값만 바꿔서 보낸다)
    private MockHttpServletRequestBuilder adminPost(String url, Map<String, String> overrides) {
        Map<String, String> params = validParams();
        params.putAll(overrides);
        MockHttpServletRequestBuilder request = post(url).with(csrf()).session(adminSession());
        params.forEach((name, value) -> request.param(name, value));
        return request;
    }

    // 문제 등록 요청을 보내고, redirect 주소(/admin/problems/{id})에서 새 문제 번호를 꺼낸다
    private Long createProblem(Map<String, String> overrides) throws Exception {
        MvcResult result = mockMvc.perform(adminPost("/admin/problems", overrides))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String redirectedUrl = result.getResponse().getRedirectedUrl();
        return Long.valueOf(redirectedUrl.substring("/admin/problems/".length()));
    }

    // ===== 접근 권한 =====

    @Test
    @DisplayName("로그인하지 않으면 로그인 화면으로 이동한다")
    void accessWithoutLogin() throws Exception {
        mockMvc.perform(get("/admin/problems"))
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("학생은 문제 관리에 접근할 수 없다 (403)")
    void accessAsStudent() throws Exception {
        mockMvc.perform(get("/admin/problems").session(sessionOf(UserRole.STUDENT)))
                .andExpect(status().isForbidden());
        mockMvc.perform(adminPost("/admin/problems", Map.of()).session(sessionOf(UserRole.STUDENT)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("관리자는 문제 목록을 볼 수 있다")
    void listAsAdmin() throws Exception {
        mockMvc.perform(get("/admin/problems").session(adminSession()))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/problem/list"))
                .andExpect(model().attributeExists("problemPage"));
    }

    @Test
    @DisplayName("문제 목록의 페이지 번호는 10개씩 보인다")
    void listPagination() throws Exception {
        for (int i = 1; i <= 101; i++) { // 한 페이지 10개 → 11페이지 이상
            problemRepository.save(Problem.builder()
                    .title("junit 관리자 페이지 " + i).content("내용")
                    .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                    .answer("0").build());
        }

        mockMvc.perform(get("/admin/problems").session(adminSession()))
                .andExpect(content().string(containsString("href=\"/admin/problems?page=9\">10</a>")))
                .andExpect(content().string(not(containsString(">11</a>"))))
                .andExpect(content().string(containsString("href=\"/admin/problems?page=10\">다음</a>")));
    }

    @Test
    @DisplayName("페이지 번호가 아주 커도 오류 없이 문제 목록이 나온다")
    void listVeryLargePage() throws Exception {
        mockMvc.perform(get("/admin/problems").param("page", "2147483647").session(adminSession()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("메인 화면의 관리자 페이지 버튼은 관리자에게만 보인다")
    void adminMenuOnIndex() throws Exception {
        mockMvc.perform(get("/").session(adminSession()))
                .andExpect(content().string(containsString("href=\"/admin\"")));
        mockMvc.perform(get("/").session(sessionOf(UserRole.STUDENT)))
                .andExpect(content().string(not(containsString("href=\"/admin\""))));
    }

    // ===== 등록 =====

    @Test
    @DisplayName("문제를 등록하면 상세 화면으로 이동하고, 비워 둔 선택 항목은 null 로 저장된다")
    void createSuccess() throws Exception {
        MvcResult result = mockMvc.perform(adminPost("/admin/problems", Map.of()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "문제가 등록되었습니다."))
                .andReturn();
        Long id = Long.valueOf(result.getResponse().getRedirectedUrl().substring("/admin/problems/".length()));

        Problem problem = problemRepository.findById(id).orElseThrow();
        assertThat(problem.getTitle()).isEqualTo("junit 정적분 계산");
        assertThat(problem.getChoices()).containsExactly("1/2", "1/3", "1/4", "1");
        assertThat(problem.getChoice5()).isNull();      // 빈 칸 → null
        assertThat(problem.getExplanation()).isNull();  // 빈 칸 → null
        assertThat(problem.getSource()).isNull();
    }

    @Test
    @DisplayName("필수 항목을 비우면 등록 화면으로 돌아오고 오류가 표시된다")
    void createWithBlankValues() throws Exception {
        mockMvc.perform(adminPost("/admin/problems", Map.of(
                        "title", "", "subject", "", "difficulty", "", "type", "", "content", "", "answer", "")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/problem/form"))
                .andExpect(model().attributeHasFieldErrors("problemForm",
                        "title", "subject", "difficulty", "type", "content", "answer"));
    }

    @Test
    @DisplayName("객관식인데 보기 1~4번 중 빈 칸이 있으면 오류가 표시된다")
    void createMultipleChoiceWithMissingChoice() throws Exception {
        mockMvc.perform(adminPost("/admin/problems", Map.of("choice3", "")))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrorCode("problemForm", "choice3", "required"));
    }

    @Test
    @DisplayName("객관식 정답이 보기 번호가 아니면 오류가 표시된다 (4지선다에 5번, 숫자가 아닌 값)")
    void createMultipleChoiceWithInvalidAnswer() throws Exception {
        mockMvc.perform(adminPost("/admin/problems", Map.of("answer", "5")))
                .andExpect(model().attributeHasFieldErrorCode("problemForm", "answer", "invalidChoice"));
        mockMvc.perform(adminPost("/admin/problems", Map.of("answer", "1/3")))
                .andExpect(model().attributeHasFieldErrorCode("problemForm", "answer", "invalidChoice"));
    }

    @Test
    @DisplayName("5번 보기가 있으면 정답으로 5를 입력할 수 있다")
    void createFiveChoices() throws Exception {
        Long id = createProblem(Map.of("choice5", "2", "answer", "5"));

        assertThat(problemRepository.findById(id).orElseThrow().getChoices()).hasSize(5);
    }

    @Test
    @DisplayName("주관식은 보기 없이 등록되고, 정답은 자유롭게 입력할 수 있다")
    void createShortAnswer() throws Exception {
        Long id = createProblem(Map.of("type", "SHORT_ANSWER", "answer", "1/3"));

        Problem problem = problemRepository.findById(id).orElseThrow();
        assertThat(problem.getType()).isEqualTo(ProblemType.SHORT_ANSWER);
        assertThat(problem.getChoices()).isEmpty();
        assertThat(problem.getAnswer()).isEqualTo("1/3");
    }

    // ===== 상세 =====

    @Test
    @DisplayName("문제 상세 화면을 볼 수 있고 (객관식 정답은 '2번' 처럼 표시), 없는 번호는 404 가 된다")
    void detail() throws Exception {
        Long id = createProblem(Map.of());

        mockMvc.perform(get("/admin/problems/" + id).session(adminSession()))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/problem/detail"))
                .andExpect(content().string(containsString("junit 정적분 계산")))
                .andExpect(content().string(containsString(">2번</p>")));

        mockMvc.perform(get("/admin/problems/-1").session(adminSession()))
                .andExpect(status().isNotFound());
    }

    // ===== 수정 =====

    @Test
    @DisplayName("수정 화면에는 기존 내용이 채워져 있다")
    void editForm() throws Exception {
        Long id = createProblem(Map.of());

        mockMvc.perform(get("/admin/problems/" + id + "/edit").session(adminSession()))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/problem/form"))
                .andExpect(model().attribute("problemId", id))
                .andExpect(content().string(containsString("value=\"junit 정적분 계산\"")));
    }

    @Test
    @DisplayName("문제를 수정하면 상세 화면으로 이동하고 변경 내용이 저장된다")
    void editSuccess() throws Exception {
        Long id = createProblem(Map.of());

        mockMvc.perform(adminPost("/admin/problems/" + id + "/edit", Map.of("title", "junit 수정된 제목", "difficulty", "HARD")))
                .andExpect(redirectedUrl("/admin/problems/" + id))
                .andExpect(flash().attribute("successMessage", "문제가 수정되었습니다."));

        em.flush();
        em.clear();
        Problem problem = problemRepository.findById(id).orElseThrow();
        assertThat(problem.getTitle()).isEqualTo("junit 수정된 제목");
        assertThat(problem.getDifficulty().name()).isEqualTo("HARD");
    }

    @Test
    @DisplayName("수정할 때 입력값이 잘못되면 수정 화면으로 돌아온다")
    void editWithInvalidValues() throws Exception {
        Long id = createProblem(Map.of());

        mockMvc.perform(adminPost("/admin/problems/" + id + "/edit", Map.of("title", "")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/problem/form"))
                .andExpect(model().attribute("problemId", id))
                .andExpect(model().attributeHasFieldErrors("problemForm", "title"));
    }

    // ===== 삭제 =====

    @Test
    @DisplayName("문제를 삭제하면 목록으로 이동한다")
    void deleteSuccess() throws Exception {
        Long id = createProblem(Map.of());
        em.flush();
        em.clear();

        mockMvc.perform(post("/admin/problems/" + id + "/delete").with(csrf()).session(adminSession()))
                .andExpect(redirectedUrl("/admin/problems"))
                .andExpect(flash().attribute("successMessage", "문제가 삭제되었습니다."));

        assertThat(problemRepository.findById(id)).isEmpty();
    }

    @Test
    @DisplayName("풀이 기록이 있는 문제는 삭제되지 않고 상세 화면에 안내 메시지가 표시된다")
    void deleteInUse() throws Exception {
        Long id = createProblem(Map.of());
        User user = userRepository.save(User.builder()
                .loginId("junit_admin_test").password("test-password").name("테스트학생")
                .email("junit_admin_test@test.com").build());
        solveHistoryRepository.save(SolveHistory.builder()
                .user(user).problem(problemRepository.findById(id).orElseThrow())
                .submittedAnswer("2").correct(true).build());
        em.flush();
        em.clear(); // 1차 캐시를 비워야 DB 외래키가 삭제를 막는 실제 상황과 같아진다

        mockMvc.perform(post("/admin/problems/" + id + "/delete").with(csrf()).session(adminSession()))
                .andExpect(redirectedUrl("/admin/problems/" + id))
                .andExpect(flash().attribute("errorMessage",
                        "풀이 기록, 오답노트 또는 모의고사에서 사용 중인 문제는 삭제할 수 없습니다."));
    }
}
