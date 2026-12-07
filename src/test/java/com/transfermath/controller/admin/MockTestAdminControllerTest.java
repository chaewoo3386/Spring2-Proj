package com.transfermath.controller.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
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
import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.MockTestProblem;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * 관리자 모의고사 관리 화면/요청 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MockTestAdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager em;

    private Problem problem1;
    private Problem problem2;
    private Problem problem3;

    @BeforeEach
    void setUp() {
        problem1 = problemRepository.save(createProblem("junit 관리 문제1"));
        problem2 = problemRepository.save(createProblem("junit 관리 문제2"));
        problem3 = problemRepository.save(createProblem("junit 관리 문제3"));
    }

    private Problem createProblem(String title) {
        return Problem.builder()
                .title(title).content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build();
    }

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

    // 올바른 등록 폼 값: 문제2 → 1번(5점), 문제1 → 2번(7점), 문제3 은 출제 안 함
    private Map<String, String> validParams() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("title", "junit 관리 모의고사");
        params.put("description", "junit 설명");
        params.put("timeLimitMinutes", "60");
        params.put("numbers[" + problem2.getId() + "]", "1");
        params.put("points[" + problem2.getId() + "]", "5");
        params.put("numbers[" + problem1.getId() + "]", "2");
        params.put("points[" + problem1.getId() + "]", "7");
        params.put("numbers[" + problem3.getId() + "]", "");
        params.put("points[" + problem3.getId() + "]", "5");
        return params;
    }

    // 관리자 세션으로 등록 요청 (overrides 에 넣은 값만 바꿔서 보낸다)
    private MockHttpServletRequestBuilder createRequest(Map<String, String> overrides) {
        Map<String, String> params = validParams();
        params.putAll(overrides);
        MockHttpServletRequestBuilder request = post("/admin/mock-tests").with(csrf()).session(sessionOf(UserRole.ADMIN));
        params.forEach((name, value) -> request.param(name, value));
        return request;
    }

    private MockHttpServletRequestBuilder validCreateRequest() {
        return createRequest(Map.of());
    }

    // 폼 전체 오류 메시지가 나오는지 확인
    private void expectGlobalError(MockHttpServletRequestBuilder request, String message) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(view().name("admin/mock-test/form"))
                .andExpect(model().attributeHasErrors("mockTestForm"))
                .andExpect(content().string(containsString(message)));
    }

    // ===== 권한 =====

    @Test
    @DisplayName("학생은 모의고사 관리 화면에 접근할 수 없다 (403)")
    void studentForbidden() throws Exception {
        mockMvc.perform(get("/admin/mock-tests").session(sessionOf(UserRole.STUDENT)))
                .andExpect(status().isForbidden());
        mockMvc.perform(validCreateRequest().session(sessionOf(UserRole.STUDENT)))
                .andExpect(status().isForbidden());
    }

    // ===== 등록 =====

    @Test
    @DisplayName("등록 화면에 전체 문제가 나오고, 배점 칸에는 기본 5점이 채워져 있다")
    void createForm() throws Exception {
        mockMvc.perform(get("/admin/mock-tests/new").session(sessionOf(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/mock-test/form"))
                .andExpect(content().string(containsString("junit 관리 문제1")))
                .andExpect(content().string(containsString(
                        "name=\"points[" + problem1.getId() + "]\" value=\"5\"")));
    }

    @Test
    @DisplayName("등록하면 상세 화면으로 이동하고, 입력한 문항 번호 순으로 문항이 저장된다")
    void create() throws Exception {
        MvcResult result = mockMvc.perform(validCreateRequest())
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "모의고사가 등록되었습니다."))
                .andReturn();

        String detailUrl = result.getResponse().getRedirectedUrl();
        Long id = Long.valueOf(detailUrl.substring(detailUrl.lastIndexOf('/') + 1));
        em.flush();
        em.clear();

        MockTest saved = mockTestRepository.findWithProblemsById(id).orElseThrow();
        assertThat(saved.getTitle()).isEqualTo("junit 관리 모의고사");
        assertThat(saved.getProblems()).extracting(item -> item.getProblem().getTitle())
                .containsExactly("junit 관리 문제2", "junit 관리 문제1");
        assertThat(saved.getProblems()).extracting(MockTestProblem::getPoints).containsExactly(5, 7);

        mockMvc.perform(get(detailUrl).session(sessionOf(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("총점 12점")))
                .andExpect(content().string(containsString("junit 관리 문제2")));
    }

    @Test
    @DisplayName("제목과 제한 시간은 필수이고, 제한 시간은 숫자여야 한다")
    void createWithInvalidBasicFields() throws Exception {
        mockMvc.perform(createRequest(Map.of("title", "", "timeLimitMinutes", "abc")))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("mockTestForm", "title", "timeLimitMinutes"))
                .andExpect(content().string(containsString("제목을 입력해 주세요.")))
                .andExpect(content().string(containsString("숫자로 입력해 주세요."))); // messages.properties
    }

    @Test
    @DisplayName("문항 번호를 하나도 입력하지 않으면 등록되지 않는다")
    void createWithoutProblems() throws Exception {
        expectGlobalError(post("/admin/mock-tests").with(csrf()).session(sessionOf(UserRole.ADMIN))
                        .param("title", "junit 빈 모의고사").param("timeLimitMinutes", "60")
                        .param("numbers[" + problem1.getId() + "]", "")
                        .param("points[" + problem1.getId() + "]", "5"),
                "출제할 문제의 문항 번호를 1개 이상 입력해 주세요.");
    }

    @Test
    @DisplayName("문항 번호가 빠지거나(1, 3) 중복되면(1, 1) 등록되지 않는다")
    void createWithInvalidNumbers() throws Exception {
        expectGlobalError(createRequest(Map.of("numbers[" + problem1.getId() + "]", "3")),
                "문항 번호는 1번부터 빠짐없이, 중복 없이 입력해 주세요. (입력한 번호: [1, 3])");
        expectGlobalError(createRequest(Map.of("numbers[" + problem1.getId() + "]", "1")),
                "문항 번호는 1번부터 빠짐없이, 중복 없이 입력해 주세요. (입력한 번호: [1, 1])");
    }

    @Test
    @DisplayName("출제할 문항의 배점이 비었거나 1~100 밖이면 등록되지 않는다")
    void createWithInvalidPoints() throws Exception {
        expectGlobalError(createRequest(Map.of("points[" + problem1.getId() + "]", "")),
                "2번 문항의 배점을 1~100 사이로 입력해 주세요.");
        expectGlobalError(createRequest(Map.of("points[" + problem2.getId() + "]", "101")),
                "1번 문항의 배점을 1~100 사이로 입력해 주세요.");
    }

    @Test
    @DisplayName("문항 번호에 정수가 아닌 값이 들어오면 등록되지 않는다")
    void createWithNonIntegerNumber() throws Exception {
        expectGlobalError(createRequest(Map.of("numbers[" + problem1.getId() + "]", "1.5")),
                "문항 번호와 배점은 정수로 입력해 주세요.");
    }

    @Test
    @DisplayName("오류로 등록 화면을 다시 보여줄 때 입력한 문항 번호와 배점이 유지된다")
    void createErrorKeepsInput() throws Exception {
        mockMvc.perform(createRequest(Map.of("title", "")))
                .andExpect(content().string(containsString(
                        "name=\"numbers[" + problem1.getId() + "]\" value=\"2\"")))
                .andExpect(content().string(containsString(
                        "name=\"points[" + problem1.getId() + "]\" value=\"7\"")));
    }

    // ===== 목록 / 삭제 =====

    @Test
    @DisplayName("목록에 문항 수와 총점이 나온다")
    void list() throws Exception {
        mockMvc.perform(validCreateRequest());

        mockMvc.perform(get("/admin/mock-tests").session(sessionOf(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("junit 관리 모의고사")))
                .andExpect(content().string(containsString("2문항")))
                .andExpect(content().string(containsString("12점")));
    }

    @Test
    @DisplayName("응시 기록이 없으면 삭제되고, 있으면 삭제되지 않고 안내 메시지가 나온다")
    void delete() throws Exception {
        MockTest deletable = MockTest.builder().title("junit 삭제 가능").timeLimitMinutes(30).build();
        deletable.addProblem(problem1, 1, 5);
        mockTestRepository.save(deletable);

        MockTest inUse = MockTest.builder().title("junit 삭제 불가").timeLimitMinutes(30).build();
        inUse.addProblem(problem1, 1, 5);
        mockTestRepository.save(inUse);
        User student = userRepository.save(User.builder()
                .loginId("junit_mock_admin01").password("test-password").name("테스트학생")
                .email("junit_mock_admin01@test.com").build());
        attemptRepository.save(MockTestAttempt.builder()
                .user(student).mockTest(inUse).startedAt(LocalDateTime.now()).build());

        mockMvc.perform(post("/admin/mock-tests/" + deletable.getId() + "/delete").with(csrf()).session(sessionOf(UserRole.ADMIN)))
                .andExpect(redirectedUrl("/admin/mock-tests"))
                .andExpect(flash().attribute("successMessage", "모의고사가 삭제되었습니다."));

        mockMvc.perform(post("/admin/mock-tests/" + inUse.getId() + "/delete").with(csrf()).session(sessionOf(UserRole.ADMIN)))
                .andExpect(redirectedUrl("/admin/mock-tests/" + inUse.getId()))
                .andExpect(flash().attribute("errorMessage", "응시 기록이 있는 모의고사는 삭제할 수 없습니다."));

        em.flush();
        em.clear();
        assertThat(mockTestRepository.findById(deletable.getId())).isEmpty();
        assertThat(mockTestRepository.findById(inUse.getId())).isPresent();
    }

    @Test
    @DisplayName("관리자 페이지 상단 메뉴에 모의고사 관리가 있다")
    void adminNavMenu() throws Exception {
        mockMvc.perform(get("/admin").session(sessionOf(UserRole.ADMIN)))
                .andExpect(content().string(containsString("href=\"/admin/mock-tests\"")));
    }

    @Test
    @DisplayName("상세 화면에 제출된 응시 결과가 점수 높은 순으로 나오고, 평균/최고 점수가 나온다")
    void detailShowsResults() throws Exception {
        MockTest mockTest = MockTest.builder().title("junit 결과 모의고사").timeLimitMinutes(60).build();
        mockTest.addProblem(problem1, 1, 4);
        mockTest.addProblem(problem2, 2, 6);
        mockTestRepository.save(mockTest);

        submittedAttempt(mockTest, "junit_mock_result01", "김학생", true, false);   // 4점
        submittedAttempt(mockTest, "junit_mock_result02", "이학생", true, true);    // 10점
        attemptRepository.save(MockTestAttempt.builder()                           // 진행 중 (결과에 없음)
                .user(saveStudent("junit_mock_result03", "박학생")).mockTest(mockTest)
                .startedAt(LocalDateTime.now()).build());

        String content = mockMvc.perform(get("/admin/mock-tests/" + mockTest.getId()).session(sessionOf(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(model().attribute("averageScore", 7.0))
                .andExpect(model().attribute("highestScore", 10))
                .andExpect(content().string(containsString("제출 <strong>2</strong>회")))
                .andReturn().getResponse().getContentAsString();

        assertThat(content.indexOf("이학생 (junit_mock_result02)"))
                .isPositive()
                .isLessThan(content.indexOf("김학생 (junit_mock_result01)")); // 점수 높은 순
        assertThat(content).doesNotContain("박학생");
        // 학생별 시험 화면 이탈 횟수 칸 (이탈하지 않았으면 0회)
        assertThat(content).contains("<th>이탈 횟수</th>", "<td>0회</td>");
    }

    private User saveStudent(String loginId, String name) {
        return userRepository.save(User.builder()
                .loginId(loginId).password("test-password").name(name)
                .email(loginId + "@test.com").build());
    }

    // 1번, 2번 문항의 정답 여부를 지정해서 제출된 응시 기록을 만든다
    private void submittedAttempt(MockTest mockTest, String loginId, String name, boolean first, boolean second) {
        MockTestAttempt attempt = MockTestAttempt.builder()
                .user(saveStudent(loginId, name)).mockTest(mockTest)
                .startedAt(LocalDateTime.now().minusMinutes(30)).build();
        attempt.addAnswer(mockTest.getProblems().get(0), "1", first);
        attempt.addAnswer(mockTest.getProblems().get(1), "1", second);
        attempt.submit(LocalDateTime.now());
        attemptRepository.save(attempt);
    }
}
