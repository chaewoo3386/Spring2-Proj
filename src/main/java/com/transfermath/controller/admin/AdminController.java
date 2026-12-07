package com.transfermath.controller.admin;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.transfermath.entity.Attendance;
import com.transfermath.entity.User;
import com.transfermath.service.AttendanceService;
import com.transfermath.service.admin.AdminDashboardService;
import com.transfermath.service.admin.AdminUserService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 대시보드와 날짜별 출석 현황.
 * /admin/** 주소는 SecurityConfig 에서 관리자(ROLE_ADMIN)만 접근할 수 있게 막는다.
 */
@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminDashboardService dashboardService;
    private final AdminUserService adminUserService;
    private final AttendanceService attendanceService;

    // 대시보드 (관리자 페이지 첫 화면)
    @GetMapping
    public String dashboard(Model model) {
        model.addAttribute("summary", dashboardService.getSummary());
        model.addAttribute("recentUsers", adminUserService.findRecentUsers());
        return "admin/dashboard";
    }

    // 날짜별 출석 현황. ?date=2026-10-01 처럼 날짜를 지정하면 그날을, 없으면 오늘을 보여준다
    // (형식이 틀리면 LocalDate 로 바꿀 수 없어서 400 Bad Request)
    @GetMapping("/attendance")
    public String attendance(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                             Model model) {
        LocalDate today = attendanceService.today();
        LocalDate shownDate = (date != null) ? date : today;

        List<User> students = adminUserService.findStudents();
        Map<Long, Attendance> attendances = attendanceService.findByDate(shownDate); // 회원 번호 → 출석 기록
        long attendedCount = students.stream().filter(student -> attendances.containsKey(student.getId())).count();

        model.addAttribute("date", shownDate);
        model.addAttribute("previousDate", shownDate.minusDays(1));
        model.addAttribute("nextDate", shownDate.isBefore(today) ? shownDate.plusDays(1) : null); // 오늘 이후로는 이동하지 않는다
        model.addAttribute("students", students);
        model.addAttribute("attendances", attendances);
        model.addAttribute("attendedCount", attendedCount);
        model.addAttribute("attendanceRate", students.isEmpty() ? 0 : Math.round(attendedCount * 100.0 / students.size()));
        return "admin/attendance";
    }
}
