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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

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
 * 관리자 회원 관리 화면/요청 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    @Autowired
    private EntityManager em;

    private User admin;
    private User student;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() {
        admin = userRepository.save(createUser("junit_users_admin", "관리자", UserRole.ADMIN));
        student = userRepository.save(createUser("junit_users_kim", "김영희", UserRole.STUDENT));
        adminSession = new MockHttpSession();
        TestLogin.login(adminSession, LoginUser.from(admin));
    }

    private User createUser(String loginId, String name, UserRole role) {
        return User.builder()
                .loginId(loginId).password("test-password").name(name)
                .email(loginId + "@test.com").role(role).build();
    }

    // ===== 목록 / 검색 =====

    @Test
    @DisplayName("회원 목록에 아이디, 이름, 이메일, 권한이 나온다")
    void list() throws Exception {
        mockMvc.perform(get("/admin/users").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/user/list"))
                .andExpect(content().string(containsString("junit_users_kim")))
                .andExpect(content().string(containsString("김영희")))
                .andExpect(content().string(containsString("junit_users_kim@test.com")));
    }

    @Test
    @DisplayName("이름으로 검색하면 일치하는 회원만 나온다")
    void search() throws Exception {
        mockMvc.perform(get("/admin/users").param("q", "영희").session(adminSession))
                .andExpect(model().attribute("keyword", "영희"))
                .andExpect(content().string(containsString("junit_users_kim")))
                .andExpect(content().string(not(containsString("junit_users_admin"))));
    }

    @Test
    @DisplayName("검색 칸을 비우고 검색하면 전체 목록이 나온다")
    void blankSearch() throws Exception {
        mockMvc.perform(get("/admin/users").param("q", "  ").session(adminSession))
                .andExpect(model().attribute("keyword", (Object) null))
                .andExpect(content().string(containsString("junit_users_admin")));
    }

    @Test
    @DisplayName("검색 결과가 여러 페이지면, 페이지 번호 링크에 검색어가 유지된다")
    void paginationKeepsKeyword() throws Exception {
        for (int i = 1; i <= 10; i++) {
            userRepository.save(createUser("junit_users_page" + i, "페이지학생" + i, UserRole.STUDENT));
        }

        mockMvc.perform(get("/admin/users").param("q", "junit_users").session(adminSession)) // 12명 → 2페이지
                .andExpect(content().string(containsString("href=\"/admin/users?q=junit_users&amp;page=1\"")))
                .andExpect(content().string(not(containsString(">다음</a>")))); // 2페이지는 한 묶음(1~10) 안에 있다
    }

    @Test
    @DisplayName("페이지 번호가 아주 커도 오류 없이 회원 목록이 나온다")
    void listVeryLargePage() throws Exception {
        mockMvc.perform(get("/admin/users").param("page", "2147483647").session(adminSession))
                .andExpect(status().isOk());
    }

    // ===== 상세 =====

    @Test
    @DisplayName("회원 상세에 학습 현황과 최근 풀이, 권한 변경 버튼이 나온다")
    void detail() throws Exception {
        Problem problem = problemRepository.save(Problem.builder()
                .title("junit 회원 상세 문제").content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build());
        solveHistoryRepository.save(SolveHistory.builder()
                .user(student).problem(problem).submittedAnswer("1").correct(true).build());

        mockMvc.perform(get("/admin/users/" + student.getId()).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/user/detail"))
                .andExpect(model().attribute("isMe", false))
                .andExpect(content().string(containsString("김영희 (junit_users_kim)")))
                .andExpect(content().string(containsString("문제 풀이 (정답률 100%)")))
                .andExpect(content().string(containsString("junit 회원 상세 문제")))
                .andExpect(content().string(containsString("관리자로 변경")));
    }

    @Test
    @DisplayName("회원 상세의 응시 기록에 이탈 횟수 칸이 있고, 아래에 이번 주 주간 리포트가 나온다")
    void detailShowsLeaveCountAndWeeklyReport() throws Exception {
        mockMvc.perform(get("/admin/users/" + student.getId()).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("weeklyReport"))
                .andExpect(content().string(containsString("<th>이탈 횟수</th>")))
                .andExpect(content().string(containsString("<h2>주간 리포트</h2>")))
                .andExpect(content().string(containsString("◀ 이전 주")))
                .andExpect(content().string(not(containsString("다음 주 ▶")))); // 이번 주 이후로는 이동하지 않는다
    }

    @Test
    @DisplayName("주간 리포트 날짜(week) 형식이 틀리면 400, 없는 회원은 날짜와 상관없이 404")
    void detailWithWeek() throws Exception {
        mockMvc.perform(get("/admin/users/" + student.getId()).param("week", "2026-11-09").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("11/9(월) ~ 11/15(일)")))
                .andExpect(content().string(containsString("다음 주 ▶")));
        mockMvc.perform(get("/admin/users/" + student.getId()).param("week", "11/09").session(adminSession))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/admin/users/-1").param("week", "2026-11-09").session(adminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("본인 상세 화면에는 권한 변경 버튼이 없다")
    void detailOfMe() throws Exception {
        mockMvc.perform(get("/admin/users/" + admin.getId()).session(adminSession))
                .andExpect(model().attribute("isMe", true))
                .andExpect(content().string(not(containsString("학생으로 변경"))))
                .andExpect(content().string(containsString("본인 계정은 권한을 바꿀 수 없습니다")));
    }

    @Test
    @DisplayName("없는 회원은 404")
    void notFound() throws Exception {
        mockMvc.perform(get("/admin/users/-1").session(adminSession))
                .andExpect(status().isNotFound());
    }

    // ===== 권한 변경 =====

    @Test
    @DisplayName("학생을 관리자로 바꾸면 상세 화면으로 돌아오고 DB 에 반영된다")
    void changeRole() throws Exception {
        mockMvc.perform(post("/admin/users/" + student.getId() + "/role").with(csrf()).param("role", "ADMIN").session(adminSession))
                .andExpect(redirectedUrl("/admin/users/" + student.getId()))
                .andExpect(flash().attribute("successMessage",
                        "권한을 '관리자'(으)로 변경했습니다. 해당 회원은 다시 로그인하면 바뀐 권한이 적용됩니다."));

        em.flush();
        em.clear();
        assertThat(userRepository.findById(student.getId()).orElseThrow().getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    @DisplayName("자기 자신의 권한은 바꿀 수 없다 (요청을 직접 보내도 막힌다)")
    void cannotChangeOwnRole() throws Exception {
        mockMvc.perform(post("/admin/users/" + admin.getId() + "/role").with(csrf()).param("role", "STUDENT").session(adminSession))
                .andExpect(redirectedUrl("/admin/users/" + admin.getId()))
                .andExpect(flash().attribute("errorMessage", "자기 자신의 권한은 바꿀 수 없습니다."));

        em.flush();
        em.clear();
        assertThat(userRepository.findById(admin.getId()).orElseThrow().getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    @DisplayName("학생은 권한을 바꿀 수 없다 (403)")
    void studentCannotChangeRole() throws Exception {
        MockHttpSession studentSession = new MockHttpSession();
        TestLogin.login(studentSession, LoginUser.from(student));

        mockMvc.perform(post("/admin/users/" + student.getId() + "/role").with(csrf()).param("role", "ADMIN").session(studentSession))
                .andExpect(status().isForbidden());
    }
}
