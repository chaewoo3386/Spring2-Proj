package com.transfermath.controller;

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
import com.transfermath.dto.WrongAnswerFilter;
import com.transfermath.dto.WrongAnswerListView;
import com.transfermath.dto.form.WrongAnswerMemoForm;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.service.SolveService;
import com.transfermath.service.WrongAnswerService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 오답노트 (과목별 목록, 상세, 메모, 복습 완료). 로그인 필요, 본인 오답노트만.
 */
@Controller
@RequestMapping("/wrong-answers")
@RequiredArgsConstructor
public class WrongAnswerController {

    private final WrongAnswerService wrongAnswerService;
    private final SolveService solveService;

    // 목록: 문제 풀기처럼 과목으로 나눠 본다 (?subject=CALCULUS, 없으면 전체)
    // 기본은 복습할 문제만, ?all=true 이면 복습 완료까지 모두
    @GetMapping
    public String list(@RequestParam(required = false) MathSubject subject,
                       @RequestParam(defaultValue = "false") boolean all,
                       @AuthenticationPrincipal LoginUser loginUser,
                       Model model) {
        WrongAnswerFilter filter = new WrongAnswerFilter(subject, all);
        WrongAnswerListView view = wrongAnswerService.findList(loginUser.getId(), filter);

        model.addAttribute("view", view);
        model.addAttribute("wrongAnswers", view.getWrongAnswers());
        model.addAttribute("filter", filter);
        model.addAttribute("subjects", MathSubject.values());
        model.addAttribute("selectedSubject", subject);
        model.addAttribute("all", all);
        model.addAttribute("totalCount", view.getTotalCount());
        model.addAttribute("notReviewedCount", view.getNotReviewedCount());
        return "wrong-answer/list";
    }

    // 상세
    @GetMapping("/{id}")
    public String detail(@PathVariable Long id,
                         @AuthenticationPrincipal LoginUser loginUser,
                         Model model) {
        WrongAnswer wrongAnswer = wrongAnswerService.findOne(id, loginUser.getId());

        WrongAnswerMemoForm memoForm = new WrongAnswerMemoForm();
        memoForm.setMemo(wrongAnswer.getMemo());
        model.addAttribute("memoForm", memoForm);

        addDetailAttributes(model, wrongAnswer, loginUser.getId());
        return "wrong-answer/detail";
    }

    // 메모 저장
    @PostMapping("/{id}/memo")
    public String updateMemo(@PathVariable Long id,
                             @Valid @ModelAttribute("memoForm") WrongAnswerMemoForm memoForm,
                             BindingResult bindingResult,
                             @AuthenticationPrincipal LoginUser loginUser,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            addDetailAttributes(model, wrongAnswerService.findOne(id, loginUser.getId()), loginUser.getId());
            return "wrong-answer/detail";
        }

        wrongAnswerService.updateMemo(id, loginUser.getId(), memoForm.getMemo());
        redirectAttributes.addFlashAttribute("successMessage", "메모를 저장했습니다.");
        return "redirect:/wrong-answers/" + id;
    }

    // 복습 완료 표시
    @PostMapping("/{id}/review")
    public String markAsReviewed(@PathVariable Long id,
                                 @AuthenticationPrincipal LoginUser loginUser,
                                 RedirectAttributes redirectAttributes) {
        wrongAnswerService.markAsReviewed(id, loginUser.getId());
        redirectAttributes.addFlashAttribute("successMessage", "복습 완료로 표시했습니다.");
        return "redirect:/wrong-answers/" + id;
    }

    // 상세 화면에 필요한 값 (메모 저장 실패로 화면을 다시 보여줄 때도 사용)
    private void addDetailAttributes(Model model, WrongAnswer wrongAnswer, Long userId) {
        model.addAttribute("wrongAnswer", wrongAnswer);
        model.addAttribute("problem", wrongAnswer.getProblem());
        model.addAttribute("attempts", solveService.findHistories(userId, wrongAnswer.getProblem().getId()));
    }
}
