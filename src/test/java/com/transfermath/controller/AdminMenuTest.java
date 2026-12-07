package com.transfermath.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.TestLogin;
import com.transfermath.dto.LoginUser;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.UserRepository;

/**
 * 메인 화면·내 정보의 메뉴와 페이지 접근 권한이 역할에 맞는지 테스트.
 * 관리자에게는 내 정보, 관리자 페이지, 로그아웃만 보이고 학생용 학습 메뉴는 보이지 않는다.
 * 관리자가 학습 화면 주소를 직접 입력해도 403 으로 막힌다.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminMenuTest {

    // 학생용 학습 메뉴 (메인 화면의 버튼 주소)
    private static final String[] STUDENT_MENUS = {"/problems", "/explanations", "/mock-tests", "/wrong-answers", "/attendance", "/weekly-report"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    private MockHttpSession login(String loginId, UserRole role) {
        User user = userRepository.save(User.builder().loginId(loginId).password("test-password").name("메뉴확인")
                .email(loginId + "@test.com").role(role).build());
        MockHttpSession session = new MockHttpSession();
        TestLogin.login(session, LoginUser.from(user));
        return session;
    }

    private static String link(String url) {
        return "href=\"" + url + "\"";
    }

    @Test
    @DisplayName("관리자 메인 화면에는 내 정보, 관리자 페이지, 로그아웃만 있고 학습 메뉴는 없다")
    void adminMainMenu() throws Exception {
        ResultActions page = mockMvc.perform(get("/").session(login("junit_menu_admin", UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(link("/mypage"))))
                .andExpect(content().string(containsString(link("/admin"))))
                .andExpect(content().string(containsString("로그아웃")));
        for (String url : STUDENT_MENUS) {
            page.andExpect(content().string(not(containsString(link(url)))));
        }
    }

    @Test
    @DisplayName("학생 메인 화면에는 학습 메뉴가 모두 있고 관리자 페이지는 없다")
    void studentMainMenu() throws Exception {
        ResultActions page = mockMvc.perform(get("/").session(login("junit_menu_student", UserRole.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(link("/mypage"))))
                .andExpect(content().string(not(containsString(link("/admin")))));
        for (String url : STUDENT_MENUS) {
            page.andExpect(content().string(containsString(link(url))));
        }
    }

    @Test
    @DisplayName("관리자가 학생 학습 화면 주소를 직접 입력하면 403 (접근 권한 없음)")
    void adminCannotOpenStudentPages() throws Exception {
        MockHttpSession admin = login("junit_menu_admin", UserRole.ADMIN);
        // Controller 에 가기 전에 Spring Security 가 막으므로, 없는 번호여도 403 이 나온다
        String[] urls = {"/problems", "/problems/1", "/problems/1/report", "/problems/results/1",
                "/explanations", "/explanations/1", "/mock-tests", "/mock-tests/1", "/mock-tests/attempts/1",
                "/wrong-answers", "/wrong-answers/1", "/attendance", "/reports", "/weekly-report", "/weekly-report?week=2026-11-16"};
        for (String url : urls) {
            mockMvc.perform(get(url).session(admin)).andExpect(status().isForbidden());
        }
        // 저장하는 요청도 막힌다 (출석 체크)
        mockMvc.perform(post("/attendance").with(csrf()).session(admin)).andExpect(status().isForbidden());
        // 관리자 페이지, 내 정보는 그대로 열린다
        mockMvc.perform(get("/admin").session(admin)).andExpect(status().isOk());
        mockMvc.perform(get("/mypage").session(admin)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("학생은 학습 화면을 그대로 쓰고, 로그인하지 않으면 로그인 화면으로 간다")
    void studentAndAnonymousAccess() throws Exception {
        MockHttpSession student = login("junit_menu_student", UserRole.STUDENT);
        for (String url : STUDENT_MENUS) {
            mockMvc.perform(get(url).session(student)).andExpect(status().isOk());
        }
        mockMvc.perform(get("/reports").session(student)).andExpect(status().isOk());
        mockMvc.perform(get("/admin").session(student)).andExpect(status().isForbidden());
        mockMvc.perform(get("/wrong-answers")).andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("내 정보: 관리자에게는 '내 오류 신고 내역'이 없고, 학생에게는 있다")
    void myPageReportLink() throws Exception {
        mockMvc.perform(get("/mypage").session(login("junit_menu_admin", UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(link("/reports")))))
                .andExpect(content().string(containsString(link("/mypage/withdraw"))));
        mockMvc.perform(get("/mypage").session(login("junit_menu_student", UserRole.STUDENT)))
                .andExpect(content().string(containsString(link("/reports"))));
    }
}
