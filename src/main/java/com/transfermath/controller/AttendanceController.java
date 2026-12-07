package com.transfermath.controller;

import java.time.YearMonth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.transfermath.dto.LoginUser;
import com.transfermath.service.AttendanceService;

import lombok.RequiredArgsConstructor;

/**
 * 출석체크 (출석 달력, 오늘 출석 체크). 로그인 필요.
 */
@Controller
@RequestMapping("/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    // 출석 달력. ?month=2026-09 처럼 연-월을 지정하면 그 달을, 없으면 이번 달을 보여준다
    // (형식이 틀리면 YearMonth 로 바꿀 수 없어서 400 Bad Request)
    @GetMapping
    public String calendar(@RequestParam(required = false) YearMonth month,
                           @AuthenticationPrincipal LoginUser loginUser,
                           Model model) {
        Long userId = loginUser.getId();
        YearMonth shownMonth = (month != null) ? month : YearMonth.from(attendanceService.today());

        model.addAttribute("calendar", attendanceService.getCalendar(userId, shownMonth));
        model.addAttribute("checkedInToday", attendanceService.hasCheckedInToday(userId));
        model.addAttribute("streak", attendanceService.countStreak(userId));
        model.addAttribute("totalCount", attendanceService.countAll(userId));
        return "attendance/calendar";
    }

    // 오늘 출석 체크
    @PostMapping
    public String checkIn(@AuthenticationPrincipal LoginUser loginUser,
                          RedirectAttributes redirectAttributes) {
        Long userId = loginUser.getId();

        boolean checkedIn;
        try {
            checkedIn = attendanceService.checkIn(userId);
        } catch (DataIntegrityViolationException e) {
            // 거의 동시에 두 번 요청된 경우: 먼저 처리된 요청이 이미 출석을 저장했다 (UNIQUE 제약 위반)
            checkedIn = false;
        }

        if (checkedIn) {
            int streak = attendanceService.countStreak(userId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "출석 체크 완료! 연속 " + streak + "일째 출석 중입니다.");
        } else {
            redirectAttributes.addFlashAttribute("noticeMessage", "오늘은 이미 출석했습니다.");
        }
        return "redirect:/attendance";
    }
}
