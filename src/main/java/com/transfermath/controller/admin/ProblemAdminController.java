package com.transfermath.controller.admin;

import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.transfermath.dto.form.ProblemForm;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.exception.BusinessException;
import com.transfermath.service.ProblemService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 관리자 문제 관리 (등록/목록/상세/수정/삭제).
 * /admin/** 주소는 SecurityConfig 에서 관리자(ROLE_ADMIN)만 접근할 수 있게 막는다.
 */
@Controller
@RequestMapping("/admin/problems")
@RequiredArgsConstructor
public class ProblemAdminController {

    private final ProblemService problemService;

    // 폼에서 빈 칸("")으로 넘어온 값은 null 로, 앞뒤 공백은 제거해서 받는다.
    // (입력하지 않은 5번 보기, 해설, 출처가 빈 문자열이 아닌 null 로 저장되도록)
    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    // 선택 상자에 보여줄 목록. @ModelAttribute 메서드는 이 Controller 의 모든 화면에 자동으로 추가된다.
    @ModelAttribute("subjects")
    public MathSubject[] subjects() {
        return MathSubject.values();
    }

    @ModelAttribute("difficulties")
    public Difficulty[] difficulties() {
        return Difficulty.values();
    }

    @ModelAttribute("problemTypes")
    public ProblemType[] problemTypes() {
        return ProblemType.values();
    }

    // 목록 (?page=0 부터 시작)
    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("problemPage", problemService.findPage(page));
        return "admin/problem/list";
    }

    // 등록 화면
    @GetMapping("/new")
    public String createForm(@ModelAttribute("problemForm") ProblemForm form) {
        return "admin/problem/form";
    }

    // 등록 처리
    @PostMapping
    public String create(@Valid @ModelAttribute("problemForm") ProblemForm form,
                         BindingResult bindingResult,
                         RedirectAttributes redirectAttributes) {
        validateByType(form, bindingResult);
        if (bindingResult.hasErrors()) {
            return "admin/problem/form";
        }

        Long id = problemService.create(form);
        redirectAttributes.addFlashAttribute("successMessage", "문제가 등록되었습니다.");
        return "redirect:/admin/problems/" + id;
    }

    // 상세
    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("problem", problemService.findById(id));
        return "admin/problem/detail";
    }

    // 수정 화면 (기존 내용을 폼에 채워서 보여준다)
    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("problemForm", ProblemForm.from(problemService.findById(id)));
        model.addAttribute("problemId", id); // problemId 가 있으면 화면이 "수정 모드"가 된다
        return "admin/problem/form";
    }

    // 수정 처리
    @PostMapping("/{id}/edit")
    public String edit(@PathVariable Long id,
                       @Valid @ModelAttribute("problemForm") ProblemForm form,
                       BindingResult bindingResult,
                       Model model,
                       RedirectAttributes redirectAttributes) {
        validateByType(form, bindingResult);
        if (bindingResult.hasErrors()) {
            model.addAttribute("problemId", id);
            return "admin/problem/form";
        }

        problemService.update(id, form);
        redirectAttributes.addFlashAttribute("successMessage", "문제가 수정되었습니다.");
        return "redirect:/admin/problems/" + id;
    }

    // 삭제 처리
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            problemService.delete(id);
        } catch (BusinessException e) {
            // 사용 중인 문제: 삭제하지 않고 상세 화면에 안내 메시지 표시
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/problems/" + id;
        }

        redirectAttributes.addFlashAttribute("successMessage", "문제가 삭제되었습니다.");
        return "redirect:/admin/problems";
    }

    // 문제 유형에 따른 추가 검증
    // 객관식: 보기 1~4번 필수(5번은 선택), 정답은 보기 번호(1~4, 5번 보기가 있으면 1~5)
    private void validateByType(ProblemForm form, BindingResult bindingResult) {
        if (form.getType() != ProblemType.MULTIPLE_CHOICE) {
            return;
        }

        String[] requiredChoices = {form.getChoice1(), form.getChoice2(), form.getChoice3(), form.getChoice4()};
        for (int i = 0; i < requiredChoices.length; i++) {
            if (requiredChoices[i] == null) { // 빈 칸은 initBinder 에 의해 null 로 들어온다
                int number = i + 1;
                bindingResult.rejectValue("choice" + number, "required", "객관식은 보기 " + number + "번을 입력해야 합니다.");
            }
        }

        int choiceCount = (form.getChoice5() == null) ? 4 : 5;
        if (form.getAnswer() != null && !form.getAnswer().matches("[1-" + choiceCount + "]")) {
            bindingResult.rejectValue("answer", "invalidChoice",
                    "객관식 정답은 보기 번호(1~" + choiceCount + ")로 입력해 주세요.");
        }
    }
}
