package com.transfermath.controller.admin;

import java.util.Arrays;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.transfermath.dto.form.ReportProcessForm;
import com.transfermath.entity.ProblemReport;
import com.transfermath.entity.enums.ReportStatus;
import com.transfermath.exception.BusinessException;
import com.transfermath.service.ProblemReportService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 관리자 문제 오류 신고 관리 (목록, 상세, 처리).
 * /admin/** 주소는 SecurityConfig 에서 관리자(ROLE_ADMIN)만 접근할 수 있게 막는다.
 */
@Controller
@RequestMapping("/admin/reports")
@RequiredArgsConstructor
public class ProblemReportAdminController {

    private final ProblemReportService reportService;

    // 목록 (?status=PENDING(기본) / RESOLVED / REJECTED / ALL, ?page=0 부터 시작)
    // 처리할 신고부터 보도록 기본은 접수 상태만. 잘못된 값이면 접수 상태로 보여준다
    @GetMapping
    public String list(@RequestParam(defaultValue = "PENDING") String status,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        ReportStatus selected = Arrays.stream(ReportStatus.values())
                .filter(s -> s.name().equals(status))
                .findFirst()
                .orElse("ALL".equals(status) ? null : ReportStatus.PENDING);

        model.addAttribute("reportPage", reportService.findPage(selected, page));
        model.addAttribute("selectedStatus", selected == null ? "ALL" : selected.name());
        model.addAttribute("statuses", ReportStatus.values());
        model.addAttribute("counts", reportService.countByStatus());
        return "admin/report/list";
    }

    // 상세 (신고 내용, 문제·정답·해설, 같은 문제의 다른 신고, 처리 폼)
    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        ProblemReport report = reportService.findById(id);

        // 처리 폼의 처음 값: 이미 처리했으면 그 결과, 아니면 처리 완료
        ReportProcessForm form = new ReportProcessForm();
        form.setStatus(report.isPending() ? ReportStatus.RESOLVED : report.getStatus());
        form.setReply(report.getAdminReply());
        model.addAttribute("processForm", form);
        addDetailAttributes(model, report);
        return "admin/report/detail";
    }

    // 처리 (처리 완료 / 반려 + 답변) → 처리할 신고 목록으로
    @PostMapping("/{id}/process")
    public String process(@PathVariable Long id,
                          @Valid @ModelAttribute("processForm") ReportProcessForm form,
                          BindingResult bindingResult,
                          Model model,
                          RedirectAttributes redirectAttributes) {
        if (!bindingResult.hasErrors()) {
            try {
                reportService.process(id, form.getStatus(), form.getReply());
                redirectAttributes.addFlashAttribute("successMessage",
                        "신고 " + id + "번을 '" + form.getStatus().getLabel() + "'(으)로 처리했습니다.");
                return "redirect:/admin/reports";
            } catch (BusinessException e) {
                model.addAttribute("errorMessage", e.getMessage());
            }
        }
        addDetailAttributes(model, reportService.findById(id));
        return "admin/report/detail";
    }

    private void addDetailAttributes(Model model, ProblemReport report) {
        model.addAttribute("report", report);
        model.addAttribute("problem", report.getProblem());
        model.addAttribute("otherReports", reportService.findOthers(report));
        model.addAttribute("resultStatuses", new ReportStatus[]{ReportStatus.RESOLVED, ReportStatus.REJECTED});
    }
}
