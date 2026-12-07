package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.TestLogin;
import com.transfermath.dto.LoginUser;
import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAttempt;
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
 * 시험 화면 이탈 기록 요청 테스트 (POST /mock-tests/attempts/{id}/leave).
 * 시험 화면 스크립트가 보내는 요청이 CSRF 토큰(요청 헤더)을 검사받고, 누적 횟수를 JSON 으로 돌려주는지,
 * 이탈 횟수가 결과 화면과 관리자 화면에 나오는지 확인한다.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MockTestLeaveControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private MockHttpSession session;
    private MockTest mockTest; // 1문항 (주관식, 정답 1, 5점) / 60분

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_leave_web01", UserRole.STUDENT));
        session = loginSession(student);

        Problem problem = problemRepository.save(Problem.builder()
                .title("junit 이탈 화면 문제").content("junit 이탈 화면 본문")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build());
        mockTest = MockTest.builder().title("junit 이탈 화면 모의고사").timeLimitMinutes(60).build();
        mockTest.addProblem(problem, 1, 5);
        mockTestRepository.save(mockTest);
    }

    private User createUser(String loginId, UserRole role) {
        return User.builder()
                .loginId(loginId).password("test-password").name("이탈학생")
                .email(loginId + "@test.com").role(role).build();
    }

    private MockHttpSession loginSession(User user) {
        MockHttpSession loginSession = new MockHttpSession();
        TestLogin.login(loginSession, LoginUser.from(user));
        return loginSession;
    }

    // 시험 시작 → 응시 번호
    private Long start() throws Exception {
        String url = mockMvc.perform(post("/mock-tests/" + mockTest.getId() + "/start").with(csrf()).session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        return Long.valueOf(url.substring(url.lastIndexOf('/') + 1));
    }

    private String leaveUrl(Long attemptId) {
        return "/mock-tests/attempts/" + attemptId + "/leave";
    }

    private int leaveCountInDb(Long attemptId) {
        em.flush();
        em.clear();
        return attemptRepository.findById(attemptId).orElseThrow().getLeaveCount();
    }

    @Test
    @DisplayName("이탈 기록 요청(CSRF 토큰은 요청 헤더)을 보낼 때마다 1씩 늘고, 누적 횟수를 JSON 으로 돌려준다")
    void recordLeave() throws Exception {
        Long attemptId = start();

        mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaveCount").value(1));
        mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session))
                .andExpect(jsonPath("$.leaveCount").value(2));

        assertThat(leaveCountInDb(attemptId)).isEqualTo(2);
    }

    @Test
    @DisplayName("CSRF 토큰이 없는 이탈 기록 요청은 403 으로 거부되고 횟수가 늘지 않는다")
    void requiresCsrfToken() throws Exception {
        Long attemptId = start();

        mockMvc.perform(post(leaveUrl(attemptId)).session(session))
                .andExpect(status().isForbidden());

        assertThat(leaveCountInDb(attemptId)).isZero();
    }

    @Test
    @DisplayName("다른 회원의 응시에 이탈을 기록할 수 없다 (404)")
    void otherStudentsAttempt() throws Exception {
        Long attemptId = start();
        MockHttpSession other = loginSession(userRepository.save(createUser("junit_leave_web02", UserRole.STUDENT)));

        mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(other))
                .andExpect(status().isNotFound());

        assertThat(leaveCountInDb(attemptId)).isZero();
    }

    @Test
    @DisplayName("관리자는 이탈 기록 요청을 보낼 수 없다 (학생 화면, 403)")
    void adminCannotRecord() throws Exception {
        Long attemptId = start();
        MockHttpSession admin = loginSession(userRepository.save(createUser("junit_leave_admin", UserRole.ADMIN)));

        mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(admin))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("시험 화면을 새로고침해도 위쪽에 이탈 횟수가 그대로 나온다")
    void examPageShowsLeaveCount() throws Exception {
        Long attemptId = start();
        mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session));
        mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session));

        mockMvc.perform(get("/mock-tests/attempts/" + attemptId).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("이탈 <strong id=\"leave-count\">2</strong>회")))
                .andExpect(content().string(containsString("data-leave-url=\"" + leaveUrl(attemptId) + "\"")))
                .andExpect(content().string(containsString("<meta name=\"_csrf_header\" content=\"X-CSRF-TOKEN\">")));
    }

    @Test
    @DisplayName("제출한 뒤에는 이탈 횟수가 늘지 않고, 결과 화면에 이탈 횟수가 나온다")
    void afterSubmit() throws Exception {
        Long attemptId = start();
        mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session));

        Long itemId = mockTest.getProblems().get(0).getId();
        mockMvc.perform(post("/mock-tests/attempts/" + attemptId + "/submit").with(csrf()).session(session)
                        .param("answers[" + itemId + "]", "1"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaveCount").value(1));

        mockMvc.perform(get("/mock-tests/attempts/" + attemptId).session(session))
                .andExpect(content().string(containsString("화면 이탈 <strong>1회</strong>")))
                .andExpect(content().string(not(containsString("자동으로 제출된 시험입니다"))));
        assertThat(leaveCountInDb(attemptId)).isEqualTo(1);
    }

    @Test
    @DisplayName("이탈 2회까지는 시험을 계속 보고, 3회가 된 진행 중 응시를 다시 열면 바로 제출 처리되어 결과 화면으로 간다 (모든 문항 미응답)")
    void leaveLimitSubmitsOnServer() throws Exception {
        Long attemptId = start();
        String examUrl = "/mock-tests/attempts/" + attemptId;
        for (int i = 0; i < MockTestAttempt.MAX_LEAVE_COUNT - 1; i++) {
            mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session));
        }

        // 2회: 시험 화면 (3회가 되면 자동 제출된다는 제한 값이 스크립트에 전달된다)
        mockMvc.perform(get(examUrl).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-leave-limit=\"3\"")))
                .andExpect(content().string(containsString("답안 제출")));

        mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session))
                .andExpect(jsonPath("$.leaveCount").value(3));

        // 3회: 시험 화면 대신 제출 처리 후 결과 화면으로
        mockMvc.perform(get(examUrl).session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(examUrl));

        em.flush();
        em.clear();
        MockTestAttempt submitted = attemptRepository.findById(attemptId).orElseThrow();
        assertThat(submitted.isSubmitted()).isTrue();
        assertThat(submitted.getScore()).isZero();
        assertThat(submitted.getCorrectCount()).isZero();
        assertThat(submitted.getLeaveCount()).isEqualTo(3);

        mockMvc.perform(get(examUrl).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("화면 이탈 <strong>3회</strong>")))
                .andExpect(content().string(containsString("화면 이탈이 3회가 되어 자동으로 제출된 시험입니다.")));
    }

    @Test
    @DisplayName("이탈 3회가 되어 시험 화면이 자동 제출하면, 그때까지 입력한 답으로 채점된다")
    void leaveLimitAutoSubmitKeepsAnswers() throws Exception {
        Long attemptId = start();
        for (int i = 0; i < MockTestAttempt.MAX_LEAVE_COUNT; i++) {
            mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session));
        }

        // 시험 화면 스크립트는 5번째 이탈 기록 요청이 끝나면 입력한 답으로 제출한다 (일반 제출과 같은 요청)
        Long itemId = mockTest.getProblems().get(0).getId();
        mockMvc.perform(post("/mock-tests/attempts/" + attemptId + "/submit").with(csrf()).session(session)
                        .param("answers[" + itemId + "]", "1"))
                .andExpect(status().is3xxRedirection());

        em.flush();
        em.clear();
        assertThat(attemptRepository.findById(attemptId).orElseThrow().getScore()).isEqualTo(5);
        mockMvc.perform(get("/mock-tests/attempts/" + attemptId).session(session))
                .andExpect(content().string(containsString("화면 이탈이 3회가 되어 자동으로 제출된 시험입니다.")));
    }

    @Test
    @DisplayName("시간 초과된 응시는 이탈 횟수가 늘지 않는다")
    void afterTimeOver() throws Exception {
        MockTestAttempt expired = attemptRepository.saveAndFlush(MockTestAttempt.builder()
                .user(student).mockTest(mockTest).startedAt(LocalDateTime.now().minusMinutes(90)).build());

        mockMvc.perform(post(leaveUrl(expired.getId())).with(csrf().asHeader()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaveCount").value(0));
    }

    @Test
    @DisplayName("관리자 모의고사 응시 결과와 회원 상세 응시 기록에 학생별 이탈 횟수가 나온다")
    void adminSeesLeaveCount() throws Exception {
        Long attemptId = start();
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post(leaveUrl(attemptId)).with(csrf().asHeader()).session(session));
        }
        Long itemId = mockTest.getProblems().get(0).getId();
        mockMvc.perform(post("/mock-tests/attempts/" + attemptId + "/submit").with(csrf()).session(session)
                .param("answers[" + itemId + "]", "1"));
        MockHttpSession admin = loginSession(userRepository.save(createUser("junit_leave_admin", UserRole.ADMIN)));

        mockMvc.perform(get("/admin/mock-tests/" + mockTest.getId()).session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<th>이탈 횟수</th>")))
                .andExpect(content().string(containsString("<td>3회</td>")));
        mockMvc.perform(get("/admin/users/" + student.getId()).session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<th>이탈 횟수</th>")))
                .andExpect(content().string(containsString("<td>3회</td>")));
    }
}
