package com.transfermath.controller.admin;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

import com.transfermath.dto.LoginUser;
import com.transfermath.dto.form.UserSearchCondition;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.exception.BusinessException;
import com.transfermath.service.WeeklyReportService;
import com.transfermath.service.admin.AdminUserService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 회원 관리 (목록/검색·정렬, CSV 내려받기, 상세와 학습 현황·주간 리포트, 권한 변경).
 * /admin/** 주소는 SecurityConfig 에서 관리자(ROLE_ADMIN)만 접근할 수 있게 막는다.
 *
 * 관리자가 회원을 삭제하는 기능은 없다. 회원을 지우면 그 회원의 학습 기록도 모두 지워지므로,
 * 회원 본인이 내 정보 화면에서 직접 탈퇴하게 한다. (UserController.withdraw)
 */
@Controller
@RequestMapping("/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;
    private final WeeklyReportService weeklyReportService;

    // 목록 (?q=검색어 &role=권한 &activity=접속 상태 &sort=정렬 &size=한 페이지 개수 &page=0 부터 시작)
    // 검색 조건은 UserSearchCondition 에 담긴다. 잘못된 값(예: role=XYZ)은 bindingResult 에 오류로 남고 그 조건은 무시된다
    @GetMapping
    public String list(@ModelAttribute("cond") UserSearchCondition cond,
                       BindingResult bindingResult,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        model.addAttribute("userPage", adminUserService.search(cond, page));
        model.addAttribute("keyword", cond.getKeyword());
        model.addAttribute("roles", UserRole.values());
        model.addAttribute("activities", UserSearchCondition.Activity.values());
        model.addAttribute("sortOrders", UserSearchCondition.SortOrder.values());
        model.addAttribute("pageSizes", UserSearchCondition.PAGE_SIZES);
        return "admin/user/list";
    }

    // 검색 조건에 맞는 회원 전체를 CSV 파일로 내려받기 (엑셀에서 열 수 있다)
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@ModelAttribute("cond") UserSearchCondition cond,
                                         BindingResult bindingResult) {
        byte[] csv = adminUserService.exportCsv(cond).getBytes(StandardCharsets.UTF_8);
        // 한글 파일 이름은 filename*=UTF-8''... 형식으로 보낸다
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("회원목록_" + LocalDate.now() + ".csv", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(csv);
    }

    // 상세 (기본 정보 + 학습 현황 + 주간 리포트)
    // ?week=2026-11-16 처럼 날짜를 지정하면 그 날짜가 속한 주의 주간 리포트를, 없으면 이번 주를 보여준다
    // (형식이 틀리면 LocalDate 로 바꿀 수 없어서 400 Bad Request)
    @GetMapping("/{id}")
    public String detail(@PathVariable Long id,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate week,
                         @AuthenticationPrincipal LoginUser loginUser,
                         Model model) {
        model.addAttribute("user", adminUserService.findById(id)); // 없는 회원이면 404
        model.addAttribute("stats", adminUserService.getStudyStats(id));
        model.addAttribute("recentSolves", adminUserService.findRecentSolves(id));
        model.addAttribute("mockTestAttempts", adminUserService.findMockTestAttempts(id));
        model.addAttribute("weeklyReport", weeklyReportService.getReport(id, week)); // 학생 주간 리포트와 같은 계산
        model.addAttribute("isMe", id.equals(loginUser.getId())); // 본인이면 권한 변경 버튼을 보여주지 않는다
        return "admin/user/detail";
    }

    // 권한 변경
    @PostMapping("/{id}/role")
    public String changeRole(@PathVariable Long id,
                             @RequestParam UserRole role,
                             @AuthenticationPrincipal LoginUser loginUser,
                             RedirectAttributes redirectAttributes) {
        try {
            adminUserService.changeRole(id, role, loginUser.getId());
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/users/" + id;
        }

        // 그 회원이 로그인 중이었다면 로그아웃된다 (AdminUserService.changeRole 참고)
        redirectAttributes.addFlashAttribute("successMessage",
                "권한을 '" + role.getLabel() + "'(으)로 변경했습니다. 해당 회원은 다시 로그인하면 바뀐 권한이 적용됩니다.");
        return "redirect:/admin/users/" + id;
    }
}
