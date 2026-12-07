package com.transfermath.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
import java.time.ZoneId;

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
import com.transfermath.dto.WeeklyReport;
import com.transfermath.entity.Attendance;
import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;

/**
 * 주간 리포트 화면 테스트 (학생 /weekly-report, 관리자 회원 상세 /admin/users/{id}).
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WeeklyReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    @Autowired
    private AttendanceRepository attendanceRepository;

    private User student;
    private User admin;
    private MockHttpSession studentSession;
    private MockHttpSession adminSession;
    private LocalDate thisMonday;

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_report_web01", UserRole.STUDENT));
        admin = userRepository.save(createUser("junit_report_admin", UserRole.ADMIN));
        studentSession = loginSession(student);
        adminSession = loginSession(admin);
        thisMonday = WeeklyReport.mondayOf(LocalDate.now(ZoneId.of("Asia/Seoul")));

        // 이번 주 기록: 미적분 2회 풀이 (1회 정답), 오늘 출석
        Problem problem = problemRepository.save(Problem.builder()
                .title("junit 주간 리포트 문제").content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build());
        solveHistoryRepository.save(SolveHistory.builder().user(student).problem(problem).submittedAnswer("1").correct(true).build());
        solveHistoryRepository.save(SolveHistory.builder().user(student).problem(problem).submittedAnswer("2").correct(false).build());
        attendanceRepository.save(Attendance.builder().user(student).attendanceDate(LocalDate.now(ZoneId.of("Asia/Seoul"))).build());
    }

    private User createUser(String loginId, UserRole role) {
        return User.builder()
                .loginId(loginId).password("test-password").name("리포트학생")
                .email(loginId + "@test.com").role(role).build();
    }

    private MockHttpSession loginSession(User user) {
        MockHttpSession session = new MockHttpSession();
        TestLogin.login(session, LoginUser.from(user));
        return session;
    }

    // ===== 학생 화면 =====

    @Test
    @DisplayName("학생 메인 화면에 [주간 리포트] 메뉴가 있다")
    void mainMenu() throws Exception {
        mockMvc.perform(get("/").session(studentSession))
                .andExpect(content().string(containsString("href=\"/weekly-report\"")))
                .andExpect(content().string(containsString("주간 리포트")));
    }

    @Test
    @DisplayName("주간 리포트: 이번 주 기간, 풀이 수·정답률·출석이 나오고 [다음 주]는 없다")
    void thisWeek() throws Exception {
        mockMvc.perform(get("/weekly-report").session(studentSession))
                .andExpect(status().isOk())
                .andExpect(view().name("weekly-report/view"))
                .andExpect(model().attributeExists("report"))
                .andExpect(content().string(containsString(
                        thisMonday.getMonthValue() + "/" + thisMonday.getDayOfMonth() + "(월)")))
                .andExpect(content().string(containsString("2회")))       // 문제 풀이
                .andExpect(content().string(containsString("50%")))       // 정답률
                .andExpect(content().string(containsString("1일")))       // 출석
                .andExpect(content().string(containsString("▲ 2회")))     // 지난주(0회)보다 2회 늘어남
                .andExpect(content().string(containsString("미적분")))
                .andExpect(content().string(containsString("공학수학")))  // 풀지 않은 과목도 표에 나온다
                .andExpect(content().string(containsString("◀ 이전 주")))
                .andExpect(content().string(containsString("/weekly-report?week=" + thisMonday.minusWeeks(1) + "#weekly-report")))
                .andExpect(content().string(not(containsString("다음 주 ▶"))));
    }

    @Test
    @DisplayName("지난주를 보면 그 주는 기록이 없어 0이고(정답률 '-'), [다음 주]로 이번 주에 돌아올 수 있다")
    void lastWeek() throws Exception {
        LocalDate lastMonday = thisMonday.minusWeeks(1);

        mockMvc.perform(get("/weekly-report").param("week", lastMonday.plusDays(2).toString()).session(studentSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        lastMonday.getMonthValue() + "/" + lastMonday.getDayOfMonth() + "(월)")))
                .andExpect(content().string(containsString("0회")))
                .andExpect(content().string(containsString("다음 주 ▶")))
                .andExpect(content().string(containsString("/weekly-report?week=" + thisMonday + "#weekly-report")));
    }

    @Test
    @DisplayName("날짜 형식이 잘못되면 400 오류 화면")
    void invalidWeek() throws Exception {
        mockMvc.perform(get("/weekly-report").param("week", "2026-13-40").session(studentSession))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/weekly-report").param("week", "abc").session(studentSession))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("로그인하지 않으면 로그인 화면으로, 관리자는 학생 주간 리포트 화면에 들어갈 수 없다 (403)")
    void access() throws Exception {
        mockMvc.perform(get("/weekly-report"))
                .andExpect(redirectedUrlPattern("**/login"));
        mockMvc.perform(get("/weekly-report").session(adminSession))
                .andExpect(status().isForbidden());
    }

    // ===== 관리자 회원 상세 =====

    @Test
    @DisplayName("관리자 회원 상세 아래에 그 회원의 주간 리포트가 학생 화면과 같은 숫자로 나온다")
    void adminUserDetail() throws Exception {
        mockMvc.perform(get("/admin/users/" + student.getId()).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/user/detail"))
                .andExpect(model().attributeExists("weeklyReport"))
                .andExpect(content().string(containsString("주간 리포트")))
                .andExpect(content().string(containsString("50%")))
                .andExpect(content().string(containsString("▲ 2회")))
                .andExpect(content().string(containsString(
                        "/admin/users/" + student.getId() + "?week=" + thisMonday.minusWeeks(1) + "#weekly-report")));
    }

    @Test
    @DisplayName("관리자가 다른 주로 이동해도 같은 회원의 리포트가 나오고, 날짜 형식이 틀리면 400")
    void adminOtherWeek() throws Exception {
        LocalDate lastMonday = thisMonday.minusWeeks(1);

        mockMvc.perform(get("/admin/users/" + student.getId()).param("week", lastMonday.toString()).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("리포트학생 (junit_report_web01)")))
                .andExpect(content().string(containsString(
                        lastMonday.getMonthValue() + "/" + lastMonday.getDayOfMonth() + "(월)")))
                .andExpect(content().string(containsString(
                        "/admin/users/" + student.getId() + "?week=" + thisMonday + "#weekly-report")));

        mockMvc.perform(get("/admin/users/" + student.getId()).param("week", "abc").session(adminSession))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("학생은 회원 상세의 주간 리포트를 볼 수 없다 (403)")
    void studentCannotOpenAdminReport() throws Exception {
        mockMvc.perform(get("/admin/users/" + student.getId()).session(studentSession))
                .andExpect(status().isForbidden());
    }
}
