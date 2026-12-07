package com.transfermath.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.transfermath.TestLogin;
import com.transfermath.dto.LoginUser;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.service.AttendanceService;

/**
 * 출석 체크가 거의 동시에 두 번 요청된 경우의 처리 테스트.
 *
 * 실제로 두 요청을 동시에 보내기는 어려우므로, AttendanceService 를 가짜(Mock)로 바꿔서
 * "두 번째 요청의 INSERT 가 UNIQUE 제약에 걸린 상황"(DataIntegrityViolationException)을 만든다.
 * DB 에는 아무것도 저장하지 않는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AttendanceControllerDuplicateTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AttendanceService attendanceService;

    @Test
    @DisplayName("UNIQUE 제약 오류가 나면 오류 화면 대신 '이미 출석했습니다' 안내를 보여준다")
    void duplicateCheckInIsTreatedAsAlreadyCheckedIn() throws Exception {
        MockHttpSession session = new MockHttpSession();
        TestLogin.login(session, new LoginUser(1L, "junit_attend", "테스트학생", UserRole.STUDENT, null));

        given(attendanceService.checkIn(1L))
                .willThrow(new DataIntegrityViolationException("ORA-00001: unique constraint (UK_ATTENDANCES_USER_DATE) violated"));

        mockMvc.perform(post("/attendance").with(csrf()).session(session))
                .andExpect(redirectedUrl("/attendance"))
                .andExpect(flash().attribute("noticeMessage", "오늘은 이미 출석했습니다."));
    }
}
