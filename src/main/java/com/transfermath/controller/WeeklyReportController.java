package com.transfermath.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.transfermath.dto.LoginUser;
import com.transfermath.service.WeeklyReportService;

import lombok.RequiredArgsConstructor;

/**
 * 학생 주간 리포트. 학생만 볼 수 있다 (SecurityConfig: /weekly-report/** 는 ROLE_STUDENT).
 * 관리자는 회원 상세 화면에서 그 회원의 주간 리포트를 본다. (AdminUserController.detail)
 *
 *  GET /weekly-report                    이번 주
 *  GET /weekly-report?week=2026-11-16    그 날짜가 속한 주 (월요일 ~ 일요일)
 */
@Controller
@RequestMapping("/weekly-report")
@RequiredArgsConstructor
public class WeeklyReportController {

    private final WeeklyReportService weeklyReportService;

    // 형식이 틀린 날짜(예: week=abc)는 LocalDate 로 바꿀 수 없어서 400 Bad Request
    @GetMapping
    public String view(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate week,
                       @AuthenticationPrincipal LoginUser loginUser,
                       Model model) {
        model.addAttribute("report", weeklyReportService.getReport(loginUser.getId(), week));
        return "weekly-report/view";
    }
}
