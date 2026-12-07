package com.transfermath.controller.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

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
import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.UserRepository;

/**
 * 관리자 회원 목록의 검색 조건, 페이지 이동, CSV 내려받기 화면/요청 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminUserSearchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    private MockHttpSession adminSession;
    private MockHttpSession studentSession;

    @BeforeEach
    void setUp() {
        User admin = userRepository.save(createUser("junit_search_admin", "관리자", UserRole.ADMIN));
        User student = userRepository.save(createUser("junit_search_kim", "김,철수", UserRole.STUDENT));
        adminSession = new MockHttpSession();
        TestLogin.login(adminSession, LoginUser.from(admin));
        studentSession = new MockHttpSession();
        TestLogin.login(studentSession, LoginUser.from(student));
    }

    private User createUser(String loginId, String name, UserRole role) {
        return User.builder()
                .loginId(loginId).password("test-password").name(name)
                .email(loginId + "@test.com").role(role).build();
    }

    @Test
    @DisplayName("검색 조건 칸과 마지막 접속 칸이 보이고, 고른 조건이 유지된다")
    void listShowsFilters() throws Exception {
        mockMvc.perform(get("/admin/users").param("q", "junit_search").param("role", "STUDENT")
                        .param("sort", "NAME").param("size", "20").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("마지막 접속")))
                .andExpect(content().string(containsString("<option value=\"STUDENT\" selected=\"selected\">학생</option>")))
                .andExpect(content().string(containsString("<option value=\"NAME\" selected=\"selected\">이름 순</option>")))
                .andExpect(content().string(containsString("<option value=\"20\" selected=\"selected\">20개씩</option>")))
                .andExpect(content().string(containsString("junit_search_kim")))
                .andExpect(content().string(not(containsString("junit_search_admin"))))
                // CSV 링크에 같은 조건이 들어간다
                .andExpect(content().string(containsString("/admin/users/export?q=junit_search&amp;role=STUDENT&amp;sort=NAME&amp;size=20")));
    }

    @Test
    @DisplayName("잘못된 조건 값(role=XYZ, sort=?, size=7)은 무시하고 기본값으로 보여준다")
    void invalidConditionsIgnored() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/users").param("role", "XYZ").param("activity", "abc")
                        .param("sort", "!!").param("size", "7").session(adminSession))
                .andExpect(status().isOk())
                .andReturn();
        Page<?> page = (Page<?>) result.getModelAndView().getModel().get("userPage");
        assertThat(page.getSize()).isEqualTo(10);
    }

    @Test
    @DisplayName("페이지 번호 링크에 검색 조건이 그대로 붙는다")
    void paginationKeepsConditions() throws Exception {
        for (int i = 0; i < 11; i++) {
            userRepository.save(createUser("junit_search_p" + i, "페이지" + i, UserRole.STUDENT));
        }
        mockMvc.perform(get("/admin/users").param("q", "junit_search_p").param("role", "STUDENT").session(adminSession))
                .andExpect(model().attribute("keyword", "junit_search_p"))
                .andExpect(content().string(containsString("href=\"/admin/users?q=junit_search_p&amp;role=STUDENT&amp;page=1\"")));
    }

    @Test
    @DisplayName("검색어에 + 나 { } 가 있어도 페이지 번호·CSV 링크에 검색어가 그대로 유지된다")
    void linksKeepSpecialCharacters() throws Exception {
        // 이메일의 + (예: kim+test@gmail.com) 는 %2B 로 바꿔야 한다. 그대로 두면 서버가 공백으로 읽어서 2쪽부터 검색어가 달라진다
        for (int i = 0; i < 11; i++) {
            userRepository.save(User.builder()
                    .loginId("junit_plus" + i).password("test-password").name("플러스" + i)
                    .email("p" + i + "+junit_plus@test.com").role(UserRole.STUDENT).build());
        }
        mockMvc.perform(get("/admin/users").param("q", "+junit_plus").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/admin/users?q=%2Bjunit_plus&amp;page=1\"")))
                .andExpect(content().string(containsString("href=\"/admin/users/export?q=%2Bjunit_plus\"")));

        // { } 도 %7B %7D 로 바꾼다. 그대로 두면 서버(Tomcat)가 잘못된 주소로 보고 400 으로 거부한다
        userRepository.save(createUser("junit_brace", "{중괄호}", UserRole.STUDENT));
        mockMvc.perform(get("/admin/users").param("q", "{중괄호}").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/admin/users/export?q=%7B%EC%A4%91%EA%B4%84%ED%98%B8%7D\"")));
    }

    @Test
    @DisplayName("CSV 내려받기: 엑셀용 BOM, 한글 파일 이름, 쉼표가 있는 이름은 따옴표로 감싼다")
    void exportCsv() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/users/export").param("q", "junit_search_kim").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", startsWith("text/csv")))
                .andExpect(header().string("Content-Disposition", startsWith("attachment;")))
                .andExpect(header().string("Content-Disposition", containsString("filename*=UTF-8''")))
                .andReturn();

        String body = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(body).startsWith("﻿번호,아이디,이름,이메일,권한,가입일,마지막 접속\r\n");
        assertThat(body).contains(",junit_search_kim,\"김,철수\",junit_search_kim@test.com,학생,");
        assertThat(body.split("\r\n")).hasSize(2);
    }

    @Test
    @DisplayName("학생은 CSV 를 내려받을 수 없다 (403)")
    void studentCannotExport() throws Exception {
        mockMvc.perform(get("/admin/users/export").session(studentSession))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("회원 상세에 마지막 접속이 보인다 (로그인한 적 없으면 '접속 기록 없음')")
    void detailShowsLastLogin() throws Exception {
        User user = userRepository.findByLoginId("junit_search_kim").orElseThrow();
        mockMvc.perform(get("/admin/users/{id}", user.getId()).session(adminSession))
                .andExpect(content().string(containsString("마지막 접속")))
                .andExpect(content().string(containsString("접속 기록 없음")));
    }
}
