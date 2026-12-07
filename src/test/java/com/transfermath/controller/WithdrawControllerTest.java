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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.TestLogin;
import com.transfermath.dto.LoginUser;
import com.transfermath.dto.form.SignupRequest;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.UserService;

/**
 * 회원 탈퇴 화면/요청 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 *
 * 탈퇴 후 로그아웃, 다른 브라우저의 세션 만료까지 확인하려면 Spring Security 의 세션 목록에 등록되어야 하므로
 * 실제 로그인 화면으로 로그인(formLogin)한 세션을 사용한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WithdrawControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long studentId;

    // 탈퇴할 학생 (아이디 junit_withdraw_web01 / 비밀번호 password123)
    @BeforeEach
    void setUp() {
        SignupRequest request = new SignupRequest();
        request.setLoginId("junit_withdraw_web01");
        request.setPassword("password123");
        request.setPasswordConfirm("password123");
        request.setName("탈퇴학생");
        request.setEmail("junit_withdraw_web01@test.com");
        studentId = userService.signup(request);
    }

    // 로그인 화면으로 로그인하고, 로그인된 세션을 돌려준다
    private MockHttpSession formLogin() throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/login").with(csrf())
                        .param("loginId", "junit_withdraw_web01").param("password", "password123"))
                .andExpect(authenticated())
                .andReturn().getRequest().getSession(false);
    }

    private MockHttpSession adminSession() {
        User admin = userRepository.save(User.builder()
                .loginId("junit_withdraw_web_admin").password(passwordEncoder.encode("password123"))
                .name("테스트관리자").email("junit_withdraw_web_admin@test.com").role(UserRole.ADMIN).build());
        MockHttpSession session = new MockHttpSession();
        TestLogin.login(session, LoginUser.from(admin));
        return session;
    }

    @Test
    @DisplayName("로그인하지 않으면 탈퇴 화면 대신 로그인 화면으로 이동한다")
    void withdrawFormRequiresLogin() throws Exception {
        mockMvc.perform(get("/mypage/withdraw"))
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("내 정보 화면에 회원 탈퇴 링크가 있고, 탈퇴 화면에는 삭제되는 기록 안내와 비밀번호 입력 폼이 나온다")
    void withdrawForm() throws Exception {
        MockHttpSession session = formLogin();

        mockMvc.perform(get("/mypage").session(session))
                .andExpect(content().string(containsString("href=\"/mypage/withdraw\"")));

        mockMvc.perform(get("/mypage/withdraw").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("user/withdraw"))
                .andExpect(content().string(containsString("되돌릴 수 없습니다")))
                .andExpect(content().string(containsString("action=\"/mypage/withdraw\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    @DisplayName("비밀번호가 맞으면 탈퇴되고, 로그아웃된 채로 메인 화면으로 이동해 안내 메시지가 나온다")
    void withdraw() throws Exception {
        MockHttpSession session = formLogin();

        mockMvc.perform(post("/mypage/withdraw").with(csrf()).session(session)
                        .param("password", "password123"))
                .andExpect(redirectedUrl("/?withdrawn"))
                .andExpect(unauthenticated());

        assertThat(session.isInvalid()).isTrue();
        assertThat(userRepository.findById(studentId)).isEmpty();

        mockMvc.perform(get("/").param("withdrawn", ""))
                .andExpect(content().string(containsString("회원 탈퇴가 완료되었습니다.")));
    }

    @Test
    @DisplayName("탈퇴해도 로그아웃과 똑같이 세션 쿠키를 지운다")
    void withdrawDeletesSessionCookie() throws Exception {
        mockMvc.perform(post("/mypage/withdraw").with(csrf()).session(formLogin())
                        .param("password", "password123"))
                .andExpect(cookie().maxAge("JSESSIONID", 0));
    }

    @Test
    @DisplayName("탈퇴한 아이디로는 로그인할 수 없다")
    void cannotLoginAfterWithdraw() throws Exception {
        mockMvc.perform(post("/mypage/withdraw").with(csrf()).session(formLogin())
                .param("password", "password123"));

        mockMvc.perform(post("/login").with(csrf())
                        .param("loginId", "junit_withdraw_web01").param("password", "password123"))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
    }

    @Test
    @DisplayName("다른 브라우저에서 로그인 중이던 세션도 만료되어 로그인 화면으로 이동한다")
    void otherSessionIsExpired() throws Exception {
        MockHttpSession otherBrowser = formLogin();
        MockHttpSession session = formLogin();

        mockMvc.perform(post("/mypage/withdraw").with(csrf()).session(session)
                .param("password", "password123"));

        mockMvc.perform(get("/problems").session(otherBrowser))
                .andExpect(redirectedUrl("/login?expired"));
    }

    @Test
    @DisplayName("비밀번호가 틀리면 탈퇴되지 않고, 탈퇴 화면에 오류 메시지가 나온다 (로그인은 유지)")
    void withdrawWithWrongPassword() throws Exception {
        MockHttpSession session = formLogin();

        mockMvc.perform(post("/mypage/withdraw").with(csrf()).session(session)
                        .param("password", "wrong-password1"))
                .andExpect(status().isOk())
                .andExpect(view().name("user/withdraw"))
                .andExpect(model().attribute("errorMessage", "비밀번호가 맞지 않습니다."))
                .andExpect(authenticated());

        assertThat(userRepository.findById(studentId)).isPresent();
        mockMvc.perform(get("/mypage").session(session)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("CSRF 토큰 없이 탈퇴 요청하면 거부된다 (403)")
    void withdrawWithoutCsrf() throws Exception {
        mockMvc.perform(post("/mypage/withdraw").session(formLogin())
                        .param("password", "password123"))
                .andExpect(status().isForbidden());

        assertThat(userRepository.findById(studentId)).isPresent();
    }

    @Test
    @DisplayName("마지막 관리자는 탈퇴 화면에 폼 대신 안내가 나오고, 탈퇴 요청을 보내도 탈퇴되지 않는다")
    void lastAdminCannotWithdraw() throws Exception {
        MockHttpSession session = adminSession();
        // 이 관리자만 남기고 나머지 관리자는 학생으로 바꾼다
        // (실제 DB 에 있는 관리자 수와 상관없이 시험하기 위해서이고, 테스트가 끝나면 롤백된다)
        userRepository.findByRoleOrderByNameAscIdAsc(UserRole.ADMIN).stream()
                .filter(admin -> !admin.getLoginId().equals("junit_withdraw_web_admin"))
                .forEach(admin -> admin.changeRole(UserRole.STUDENT));
        userRepository.flush();

        mockMvc.perform(get("/mypage/withdraw").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("마지막 관리자는 탈퇴할 수 없습니다.")))
                .andExpect(content().string(not(containsString("action=\"/mypage/withdraw\""))));

        mockMvc.perform(post("/mypage/withdraw").with(csrf()).session(session)
                        .param("password", "password123"))
                .andExpect(status().isOk())
                .andExpect(view().name("user/withdraw"))
                .andExpect(model().attribute("errorMessage", containsString("마지막 관리자는 탈퇴할 수 없습니다.")))
                .andExpect(content().string(not(containsString("action=\"/mypage/withdraw\""))));

        assertThat(userRepository.findByLoginId("junit_withdraw_web_admin")).isPresent();
    }

    @Test
    @DisplayName("다른 관리자가 있으면 관리자도 탈퇴 폼이 나오고 탈퇴할 수 있다")
    void adminCanWithdrawWhenAnotherAdminExists() throws Exception {
        MockHttpSession session = adminSession();
        userRepository.save(User.builder()
                .loginId("junit_withdraw_web_admin2").password(passwordEncoder.encode("password123"))
                .name("다른관리자").email("junit_withdraw_web_admin2@test.com").role(UserRole.ADMIN).build());

        mockMvc.perform(get("/mypage/withdraw").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/mypage/withdraw\"")))
                .andExpect(content().string(not(containsString("마지막 관리자는 탈퇴할 수 없습니다."))));

        // 비밀번호가 틀리면 오류 메시지와 함께 폼이 다시 나온다
        mockMvc.perform(post("/mypage/withdraw").with(csrf()).session(session)
                        .param("password", "wrong-password1"))
                .andExpect(view().name("user/withdraw"))
                .andExpect(model().attribute("errorMessage", "비밀번호가 맞지 않습니다."))
                .andExpect(content().string(containsString("action=\"/mypage/withdraw\"")));

        mockMvc.perform(post("/mypage/withdraw").with(csrf()).session(session)
                        .param("password", "password123"))
                .andExpect(redirectedUrl("/?withdrawn"))
                .andExpect(unauthenticated());

        assertThat(userRepository.findByLoginId("junit_withdraw_web_admin")).isEmpty();
        assertThat(userRepository.findByLoginId("junit_withdraw_web_admin2")).isPresent();
    }
}
