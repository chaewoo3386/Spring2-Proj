package com.transfermath.controller.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
import java.util.Map;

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
import com.transfermath.entity.Attendance;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.AttendanceService;

/**
 * 관리자 대시보드, 출석 현황, 관리자 권한 확인(Spring Security) 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User admin;
    private User student1; // 오늘 출석
    private User student2; // 오늘 결석
    private LocalDate today;

    @BeforeEach
    void setUp() {
        admin = userRepository.save(createUser("junit_admin_web01", "관리자", UserRole.ADMIN));
        student1 = userRepository.save(createUser("junit_admin_web02", "가학생", UserRole.STUDENT));
        student2 = userRepository.save(createUser("junit_admin_web03", "나학생", UserRole.STUDENT));
        today = attendanceService.today();
        attendanceRepository.save(Attendance.builder().user(student1).attendanceDate(today).build());
    }

    private User createUser(String loginId, String name, UserRole role) {
        return User.builder()
                .loginId(loginId).password("test-password").name(name)
                .email(loginId + "@test.com").role(role).build();
    }

    private MockHttpSession loginSession(User user) {
        MockHttpSession session = new MockHttpSession();
        TestLogin.login(session, LoginUser.from(user));
        return session;
    }

    // ===== 권한 확인 =====

    @Test
    @DisplayName("학생은 관리자 페이지에 접근할 수 없다 (403)")
    void studentForbidden() throws Exception {
        for (String url : new String[] {"/admin", "/admin/attendance", "/admin/users"}) {
            mockMvc.perform(get(url).session(loginSession(student1)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("로그인하지 않으면 관리자 페이지 대신 로그인 화면으로 이동한다")
    void anonymousRedirectedToLogin() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(redirectedUrlPattern("**/login"));
    }

    // ===== 권한 변경 → 로그인 세션 만료 =====
    // 권한은 로그인할 때 세션에 저장되므로, 권한이 바뀐 회원은 로그아웃시키고 다시 로그인하게 한다.
    // 실제 로그인 화면으로 로그인해야 Spring Security 의 세션 목록(SessionRegistry)에 등록되므로 formLogin() 을 사용한다.

    // 로그인 화면으로 로그인하고, 로그인된 세션을 돌려준다
    private MockHttpSession formLogin(String loginId) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/login").with(csrf())
                        .param("loginId", loginId).param("password", "password123"))
                .andExpect(authenticated())
                .andReturn().getRequest().getSession(false);
    }

    private User saveWithPassword(String loginId, UserRole role) {
        return userRepository.save(User.builder()
                .loginId(loginId).password(passwordEncoder.encode("password123")).name("테스트회원")
                .email(loginId + "@test.com").role(role).build());
    }

    private void changeRole(User target, UserRole role) throws Exception {
        mockMvc.perform(post("/admin/users/" + target.getId() + "/role").with(csrf())
                        .param("role", role.name()).session(loginSession(admin)))
                .andExpect(redirectedUrl("/admin/users/" + target.getId()));
    }

    @Test
    @DisplayName("관리자를 학생으로 바꾸면 그 회원은 바로 로그아웃되고, 다시 로그인하면 관리자 페이지에 접근할 수 없다")
    void demotedAdminIsLoggedOut() throws Exception {
        User otherAdmin = saveWithPassword("junit_admin_web04", UserRole.ADMIN);
        MockHttpSession otherSession = formLogin("junit_admin_web04");
        mockMvc.perform(get("/admin").session(otherSession)).andExpect(status().isOk());

        changeRole(otherAdmin, UserRole.STUDENT); // 다른 관리자가 권한을 바꿈

        // 그 회원의 다음 요청: 세션이 만료되어 로그인 화면으로 (안내 메시지 표시)
        mockMvc.perform(get("/admin").session(otherSession))
                .andExpect(redirectedUrl("/login?expired"));

        // 다시 로그인하면 학생 권한이므로 403, 메인 화면에 관리자 메뉴도 없다
        MockHttpSession newSession = formLogin("junit_admin_web04");
        mockMvc.perform(get("/admin").session(newSession)).andExpect(status().isForbidden());
        mockMvc.perform(get("/").session(newSession))
                .andExpect(content().string(not(containsString("href=\"/admin\""))));
    }

    @Test
    @DisplayName("학생을 관리자로 바꾸면 그 회원은 로그아웃되고, 다시 로그인하면 관리자 페이지에 접근할 수 있다")
    void promotedStudentGetsAdminAfterLogin() throws Exception {
        User student = saveWithPassword("junit_admin_web05", UserRole.STUDENT);
        MockHttpSession studentSession = formLogin("junit_admin_web05");

        changeRole(student, UserRole.ADMIN);

        mockMvc.perform(get("/problems").session(studentSession))
                .andExpect(redirectedUrl("/login?expired"));
        MockHttpSession newSession = formLogin("junit_admin_web05");
        mockMvc.perform(get("/admin").session(newSession)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("권한이 바뀌지 않은 다른 회원의 로그인은 그대로 유지된다")
    void otherSessionsAreKept() throws Exception {
        saveWithPassword("junit_admin_web06", UserRole.STUDENT);
        User target = saveWithPassword("junit_admin_web07", UserRole.STUDENT);
        MockHttpSession keptSession = formLogin("junit_admin_web06");

        changeRole(target, UserRole.ADMIN);

        mockMvc.perform(get("/problems").session(keptSession)).andExpect(status().isOk());
    }

    // ===== 대시보드 =====

    @Test
    @DisplayName("대시보드에 요약 숫자, 최근 가입 회원, 관리 메뉴가 나온다")
    void dashboard() throws Exception {
        mockMvc.perform(get("/admin").session(loginSession(admin)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"))
                .andExpect(model().attributeExists("summary"))
                .andExpect(content().string(containsString("junit_admin_web03"))) // 가장 최근 가입
                .andExpect(content().string(containsString("href=\"/admin/users\"")))
                .andExpect(content().string(containsString("href=\"/admin/attendance\"")))
                .andExpect(content().string(containsString("href=\"/admin/problems\"")))
                .andExpect(content().string(containsString("href=\"/admin/mock-tests\"")));
    }

    // ===== 출석 현황 =====

    @Test
    @DisplayName("출석 현황: 기본은 오늘이고, 학생별 출석/결석이 나온다 (관리자는 목록에 없음)")
    @SuppressWarnings("unchecked")
    void attendanceToday() throws Exception {
        String content = mockMvc.perform(get("/admin/attendance").session(loginSession(admin)))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/attendance"))
                .andExpect(model().attribute("date", today))
                .andExpect(model().attribute("nextDate", (Object) null)) // 오늘 이후로는 이동하지 않음
                .andReturn().getResponse().getContentAsString();

        assertThat(content).contains("가학생", "나학생").doesNotContain("junit_admin_web01");

        Map<Long, Attendance> attendances = (Map<Long, Attendance>) mockMvc
                .perform(get("/admin/attendance").session(loginSession(admin)))
                .andReturn().getModelAndView().getModel().get("attendances");
        assertThat(attendances).containsKey(student1.getId()).doesNotContainKey(student2.getId());
    }

    @Test
    @DisplayName("지난 날짜를 지정하면 그날 출석 현황이 나오고, 다음 날 링크가 나온다")
    void attendancePastDate() throws Exception {
        LocalDate yesterday = today.minusDays(1);
        attendanceRepository.save(Attendance.builder().user(student2).attendanceDate(yesterday).build());

        mockMvc.perform(get("/admin/attendance").param("date", yesterday.toString()).session(loginSession(admin)))
                .andExpect(model().attribute("date", yesterday))
                .andExpect(model().attribute("nextDate", today))
                .andExpect(content().string(containsString("href=\"/admin/attendance?date=" + today + "\"")));
    }

    @Test
    @DisplayName("날짜 형식이 잘못되면 400 Bad Request")
    void attendanceInvalidDate() throws Exception {
        mockMvc.perform(get("/admin/attendance").param("date", "2026-13-01").session(loginSession(admin)))
                .andExpect(status().isBadRequest());
    }
}
