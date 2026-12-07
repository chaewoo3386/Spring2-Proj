package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.LoginUser;
import com.transfermath.dto.form.SignupRequest;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.UserService;

import jakarta.persistence.EntityManager;

/**
 * 로그인 / 로그아웃 / 로그인 필요 페이지 / CSRF 테스트 (Spring Security).
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 *
 * POST 요청에는 .with(csrf()) 로 CSRF 토큰을 넣는다. (실제 화면에서는 th:action 폼에 자동으로 들어간다)
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager em;

    // 각 테스트 전에 로그인할 회원을 가입시켜 둔다 (아이디 junit_login01 / 비밀번호 password123)
    @BeforeEach
    void setUp() {
        SignupRequest request = new SignupRequest();
        request.setLoginId("junit_login01");
        request.setPassword("password123");
        request.setPasswordConfirm("password123");
        request.setName("테스트학생");
        request.setEmail("junit_login01@test.com");
        userService.signup(request);
    }

    // 로그인 화면으로 로그인한다 (POST /login → Spring Security 가 처리)
    private MvcResult login(String loginId, String password) throws Exception {
        return mockMvc.perform(post("/login").with(csrf())
                        .param("loginId", loginId)
                        .param("password", password))
                .andReturn();
    }

    private MockHttpSession loggedInSession() throws Exception {
        return (MockHttpSession) login("junit_login01", "password123").getRequest().getSession(false);
    }

    // ===== 로그인 =====

    @Test
    @DisplayName("GET /login 은 로그인 화면을 보여주고, 폼에는 CSRF 토큰이 자동으로 들어간다")
    void loginForm() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("user/login"))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    @DisplayName("아이디/비밀번호가 맞으면 로그인되고 메인으로 이동한다. 세션에는 비밀번호 해시가 남지 않는다")
    void loginSuccess() throws Exception {
        MvcResult result = mockMvc.perform(post("/login").with(csrf())
                        .param("loginId", "junit_login01")
                        .param("password", "password123"))
                .andExpect(redirectedUrl("/"))
                .andExpect(authenticated().withUsername("junit_login01").withRoles("STUDENT"))
                .andReturn();

        // Spring Security 는 로그인 정보(SecurityContext)를 세션에 저장한다
        SecurityContext context = (SecurityContext) result.getRequest().getSession()
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        LoginUser loginUser = (LoginUser) context.getAuthentication().getPrincipal();
        assertThat(loginUser.getName()).isEqualTo("테스트학생");
        assertThat(loginUser.getPassword()).isNull(); // 로그인 확인 후 지워진다 (eraseCredentials)
    }

    @Test
    @DisplayName("비밀번호가 틀리거나 없는 아이디면 로그인 화면으로 돌아오고, 같은 오류 메시지가 나온다")
    void loginFail() throws Exception {
        mockMvc.perform(post("/login").with(csrf()).param("loginId", "junit_login01").param("password", "wrong-password1"))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
        mockMvc.perform(post("/login").with(csrf()).param("loginId", "junit_no_such_user").param("password", "password123"))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        mockMvc.perform(get("/login").param("error", ""))
                .andExpect(content().string(containsString("아이디 또는 비밀번호가 맞지 않습니다.")));
    }

    @Test
    @DisplayName("로그인하면 세션 ID 가 바뀐다 (세션 고정 공격 방지)")
    void sessionIdChangesOnLogin() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String before = session.getId();

        mockMvc.perform(post("/login").with(csrf()).session(session)
                        .param("loginId", "junit_login01").param("password", "password123"))
                .andExpect(authenticated());

        assertThat(session.getId()).isNotEqualTo(before);
    }

    @Test
    @DisplayName("CSRF 토큰 없이 로그인하면 거부된다 (403)")
    void loginWithoutCsrf() throws Exception {
        mockMvc.perform(post("/login").param("loginId", "junit_login01").param("password", "password123"))
                .andExpect(status().isForbidden())
                .andExpect(unauthenticated());
    }

    // ===== 로그인이 필요한 페이지 =====

    @Test
    @DisplayName("로그인하지 않고 내 정보에 접근하면 로그인 화면으로 가고, 로그인하면 원래 페이지로 돌아온다")
    void redirectToOriginalPageAfterLogin() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(get("/mypage").session(session))
                .andExpect(redirectedUrlPattern("**/login"));

        // Spring Security 가 원래 주소를 세션에 기억해 두었다가 로그인 후 그곳으로 보낸다
        // (?continue 는 Spring Security 가 "저장해 둔 요청으로 돌아온 것"을 표시하려고 붙이는 값)
        mockMvc.perform(post("/login").with(csrf()).session(session)
                        .param("loginId", "junit_login01").param("password", "password123"))
                .andExpect(redirectedUrl("http://localhost/mypage?continue"));
    }

    @Test
    @DisplayName("로그인한 세션으로 내 정보 페이지에 접근할 수 있다")
    void myPageAfterLogin() throws Exception {
        mockMvc.perform(get("/mypage").session(loggedInSession()))
                .andExpect(status().isOk())
                .andExpect(view().name("user/mypage"))
                .andExpect(content().string(containsString("junit_login01")))
                .andExpect(content().string(containsString("학생")));
    }

    @Test
    @DisplayName("메인, 로그인, 회원가입, 정적 파일은 로그인 없이 접근할 수 있다")
    void publicPagesWithoutLogin() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk());
        mockMvc.perform(get("/login")).andExpect(status().isOk());
        mockMvc.perform(get("/signup")).andExpect(status().isOk());
        mockMvc.perform(get("/css/style.css")).andExpect(status().isOk());
        // 브라우저 탭 아이콘 (static/favicon.ico): 없으면 브라우저 콘솔에 404 가 찍힌다
        mockMvc.perform(get("/favicon.ico"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/x-icon"));
    }

    @Test
    @DisplayName("로그인했더라도 CSRF 토큰이 없는 POST 요청은 거부된다 (403)")
    void postWithoutCsrf() throws Exception {
        mockMvc.perform(post("/attendance").session(loggedInSession()))
                .andExpect(status().isForbidden());
    }

    // ===== 로그아웃 =====

    @Test
    @DisplayName("로그아웃하면 세션이 삭제되고 메인으로 이동해 안내 메시지가 나온다")
    void logout() throws Exception {
        MockHttpSession session = loggedInSession();

        mockMvc.perform(post("/logout").with(csrf()).session(session))
                .andExpect(redirectedUrl("/?logout"))
                .andExpect(unauthenticated());
        assertThat(session.isInvalid()).isTrue();

        mockMvc.perform(get("/").param("logout", ""))
                .andExpect(content().string(containsString("로그아웃되었습니다.")));
    }

    @Test
    @DisplayName("로그인에 성공하면 마지막 접속 시각이 기록되고, 비밀번호가 틀리면 기록되지 않는다")
    void loginRecordsLastLoginAt() throws Exception {
        assertThat(lastLoginAt()).isNull();

        login("junit_login01", "wrong-password");
        assertThat(lastLoginAt()).isNull();

        LocalDateTime before = LocalDateTime.now().minusSeconds(1);
        login("junit_login01", "password123");
        assertThat(lastLoginAt()).isAfter(before);
    }

    // DB 에 저장된 마지막 접속 시각 (1차 캐시를 비우고 다시 읽는다)
    private LocalDateTime lastLoginAt() {
        em.flush();
        em.clear();
        return userRepository.findByLoginId("junit_login01").orElseThrow().getLastLoginAt();
    }

    @Test
    @DisplayName("로그아웃하면 세션 쿠키를 지운다 (쿠키가 바뀌어야 브라우저가 뒤로 가기 때 보관해 둔 화면을 버린다)")
    void logoutDeletesSessionCookie() throws Exception {
        mockMvc.perform(post("/logout").with(csrf()).session(loggedInSession()))
                .andExpect(cookie().maxAge("JSESSIONID", 0));
    }

    @Test
    @DisplayName("로그아웃한 세션으로는 로그인이 필요한 페이지에 접근할 수 없다")
    void cannotUseSessionAfterLogout() throws Exception {
        MockHttpSession session = loggedInSession();
        mockMvc.perform(post("/logout").with(csrf()).session(session));

        mockMvc.perform(get("/mypage").session(new MockHttpSession())) // 로그아웃 후 브라우저는 새 세션을 받는다
                .andExpect(redirectedUrlPattern("**/login"));
    }

    // ===== 메인 화면 메뉴 =====

    @Test
    @DisplayName("메인 화면: 로그인 전에는 로그인 링크, 로그인 후에는 이름과 로그아웃 버튼이 보인다")
    void indexMenu() throws Exception {
        // HTML 주석에도 "로그아웃" 글자가 있으므로, 글자 대신 로그인 링크/로그아웃 폼 주소로 확인한다
        mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("href=\"/login\"")))
                .andExpect(content().string(not(containsString("action=\"/logout\""))));

        mockMvc.perform(get("/").session(loggedInSession()))
                .andExpect(content().string(containsString("테스트학생")))
                .andExpect(content().string(containsString("action=\"/logout\"")))
                .andExpect(content().string(not(containsString("href=\"/login\""))));
    }

    @Test
    @DisplayName("로그인 유지 주소(/keep-alive)는 로그인한 경우 내용 없이 204 를 돌려준다")
    void keepAlive() throws Exception {
        mockMvc.perform(get("/keep-alive").session(loggedInSession()))
                .andExpect(status().isNoContent());
    }
}
