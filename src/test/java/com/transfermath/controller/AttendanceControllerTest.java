package com.transfermath.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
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

import java.time.LocalDate;
import java.time.YearMonth;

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
import com.transfermath.entity.Attendance;
import com.transfermath.entity.User;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.AttendanceService;

/**
 * 출석체크 화면/요청 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AttendanceControllerTest {

    // 출석 체크 버튼이 있는 폼 (오늘 출석하면 사라진다)
    private static final String CHECK_IN_FORM = "action=\"/attendance\"";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private AttendanceService attendanceService;

    private User student;
    private MockHttpSession session;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        student = userRepository.save(User.builder()
                .loginId("junit_attend_web01").password("test-password").name("테스트학생")
                .email("junit_attend_web01@test.com").build());
        session = new MockHttpSession();
        TestLogin.login(session, LoginUser.from(student));
        today = attendanceService.today();
    }

    private void attend(LocalDate date) {
        attendanceRepository.save(Attendance.builder().user(student).attendanceDate(date).build());
    }

    @Test
    @DisplayName("로그인하지 않으면 출석체크 화면에 접근할 수 없다")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/attendance"))
                .andExpect(redirectedUrlPattern("**/login"));
        mockMvc.perform(post("/attendance").with(csrf()))
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("오늘 출석 전이면 이번 달 달력과 출석 체크 버튼이 나온다")
    void calendarBeforeCheckIn() throws Exception {
        mockMvc.perform(get("/attendance").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("attendance/calendar"))
                .andExpect(model().attribute("checkedInToday", false))
                .andExpect(model().attribute("streak", 0))
                .andExpect(model().attribute("totalCount", 0L))
                .andExpect(content().string(containsString(CHECK_IN_FORM)))
                .andExpect(content().string(containsString(
                        today.getYear() + "년 " + today.getMonthValue() + "월")))
                .andExpect(content().string(not(containsString("다음 달 ▶")))); // 이번 달 이후로는 이동하지 않음
    }

    @Test
    @DisplayName("출석 체크하면 완료 메시지가 나오고, 버튼 대신 '오늘 출석 완료'가 표시된다")
    void checkIn() throws Exception {
        mockMvc.perform(post("/attendance").with(csrf()).session(session))
                .andExpect(redirectedUrl("/attendance"))
                .andExpect(flash().attribute("successMessage", "출석 체크 완료! 연속 1일째 출석 중입니다."));

        mockMvc.perform(get("/attendance").session(session))
                .andExpect(model().attribute("checkedInToday", true))
                .andExpect(model().attribute("totalCount", 1L))
                .andExpect(content().string(containsString("오늘 출석 완료")))
                .andExpect(content().string(not(containsString(CHECK_IN_FORM))));
    }

    @Test
    @DisplayName("어제까지 연속 출석했으면 완료 메시지에 이어진 연속 일수가 나온다")
    void checkInContinuesStreak() throws Exception {
        attend(today.minusDays(1));
        attend(today.minusDays(2));

        mockMvc.perform(post("/attendance").with(csrf()).session(session))
                .andExpect(flash().attribute("successMessage", "출석 체크 완료! 연속 3일째 출석 중입니다."));
    }

    @Test
    @DisplayName("오늘 이미 출석했으면 다시 저장하지 않고 안내 메시지를 보여준다")
    void checkInTwice() throws Exception {
        mockMvc.perform(post("/attendance").with(csrf()).session(session));

        mockMvc.perform(post("/attendance").with(csrf()).session(session))
                .andExpect(redirectedUrl("/attendance"))
                .andExpect(flash().attribute("noticeMessage", "오늘은 이미 출석했습니다."));

        mockMvc.perform(get("/attendance").session(session))
                .andExpect(model().attribute("totalCount", 1L));
    }

    @Test
    @DisplayName("지난 달을 지정해서 볼 수 있고, 이전 달/다음 달 링크가 나온다")
    void pastMonth() throws Exception {
        attend(LocalDate.of(2026, 1, 5));
        attend(LocalDate.of(2026, 1, 6));

        mockMvc.perform(get("/attendance").param("month", "2026-01").session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("calendar",
                        hasProperty("month", is(YearMonth.of(2026, 1)))))
                .andExpect(model().attribute("calendar",
                        hasProperty("attendedCount", is(2))))
                .andExpect(content().string(containsString("2026년 1월")))
                .andExpect(content().string(containsString("href=\"/attendance?month=2025-12\"")))
                .andExpect(content().string(containsString("href=\"/attendance?month=2026-02\"")));
    }

    @Test
    @DisplayName("월 형식이 잘못되면 400 Bad Request")
    void invalidMonth() throws Exception {
        mockMvc.perform(get("/attendance").param("month", "2026-13").session(session))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("메인 화면에 출석체크 메뉴가 있다")
    void indexMenu() throws Exception {
        mockMvc.perform(get("/").session(session))
                .andExpect(content().string(containsString("href=\"/attendance\"")));
    }
}
