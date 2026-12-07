package com.transfermath.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.transfermath.dto.LoginUser;
import com.transfermath.dto.form.ProblemReportForm;
import com.transfermath.entity.enums.ReportType;
import com.transfermath.exception.BusinessException;
import com.transfermath.service.ProblemReportService;
import com.transfermath.service.ProblemService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 문제 오류 신고 (학생). 로그인 필요.
 * 문제 풀기·풀이 결과·해설·오답노트 화면의 "오류 신고" 링크로 들어온다.
 * 관리자 처리는 ProblemReportAdminController.
 */
@Controller
@RequiredArgsConstructor
public class ProblemReportController {

    private final ProblemReportService reportService;
    private final ProblemService problemService;

    // 신고 화면 (어떤 문제인지 보여주고, 종류와 내용을 입력받는다)
    @GetMapping("/problems/{id}/report")
    public String form(@PathVariable Long id, Model model) {
        model.addAttribute("reportForm", new ProblemReportForm());
        addFormAttributes(model, id);
        return "report/form";
    }

    // 신고 접수 → 내 신고 내역으로 이동
    @PostMapping("/problems/{id}/report")
    public String report(@PathVariable Long id,
                         @Valid @ModelAttribute("reportForm") ProblemReportForm form,
                         BindingResult bindingResult,
                         @AuthenticationPrincipal LoginUser loginUser,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            addFormAttributes(model, id);
            return "report/form";
        }
        try {
            reportService.report(loginUser.getId(), id, form.getType(), form.getContent());
        } catch (BusinessException e) {
            // 처리를 기다리는 신고가 이미 있는 경우
            model.addAttribute("errorMessage", e.getMessage());
            addFormAttributes(model, id);
            return "report/form";
        }
        redirectAttributes.addFlashAttribute("successMessage", "신고가 접수되었습니다. 관리자가 확인한 뒤 답변을 남깁니다.");
        return "redirect:/reports";
    }

    // 내 신고 내역 (처리 상태와 관리자 답변)
    @GetMapping("/reports")
    public String myReports(@AuthenticationPrincipal LoginUser loginUser, Model model) {
        model.addAttribute("reports", reportService.findMine(loginUser.getId()));
        return "report/list";
    }

    private void addFormAttributes(Model model, Long problemId) {
        model.addAttribute("problem", problemService.findById(problemId)); // 없는 문제면 404
        model.addAttribute("types", ReportType.values());
    }
}
