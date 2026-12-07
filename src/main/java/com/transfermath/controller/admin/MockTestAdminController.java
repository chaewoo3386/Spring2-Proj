package com.transfermath.controller.admin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.transfermath.dto.form.MockTestForm;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.Problem;
import com.transfermath.exception.BusinessException;
import com.transfermath.service.MockTestAttemptService;
import com.transfermath.service.MockTestService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 관리자 모의고사 관리 (목록/등록/상세/삭제).
 * /admin/** 주소는 SecurityConfig 에서 관리자(ROLE_ADMIN)만 접근할 수 있게 막는다.
 *
 * 수정 기능은 없다. 학생이 응시한 뒤 문항이 바뀌면 이미 채점된 점수와 맞지 않게 되기 때문이다.
 * (응시 기록이 없을 때는 삭제 후 다시 등록하면 된다)
 */
@Controller
@RequestMapping("/admin/mock-tests")
@RequiredArgsConstructor
public class MockTestAdminController {

    // 등록 화면에 미리 채워 두는 배점
    private static final int DEFAULT_POINTS = 5;

    private final MockTestService mockTestService;
    private final MockTestAttemptService attemptService;

    // 빈 칸("")은 null 로, 앞뒤 공백은 제거해서 받는다 (설명을 비우면 null 로 저장)
    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    // 목록
    @GetMapping
    public String list(Model model) {
        model.addAttribute("mockTests", mockTestService.findAll());
        return "admin/mock-test/list";
    }

    // 등록 화면 (모든 문제의 배점 칸에 기본 배점을 채워 둔다)
    @GetMapping("/new")
    public String createForm(@ModelAttribute("mockTestForm") MockTestForm form, Model model) {
        List<Problem> problems = mockTestService.findAllProblems();
        for (Problem problem : problems) {
            form.getPoints().put(problem.getId(), DEFAULT_POINTS);
        }
        model.addAttribute("problems", problems);
        return "admin/mock-test/form";
    }

    // 등록 처리
    @PostMapping
    public String create(@Valid @ModelAttribute("mockTestForm") MockTestForm form,
                         BindingResult bindingResult,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        validateItems(form, bindingResult);
        if (bindingResult.hasErrors()) {
            model.addAttribute("problems", mockTestService.findAllProblems());
            return "admin/mock-test/form";
        }

        Long id = mockTestService.create(form);
        redirectAttributes.addFlashAttribute("successMessage", "모의고사가 등록되었습니다.");
        return "redirect:/admin/mock-tests/" + id;
    }

    // 상세 (문항 구성 + 응시 결과)
    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("mockTest", mockTestService.findWithProblems(id));
        model.addAttribute("attemptCount", mockTestService.countAttempts(id));

        // 제출된 응시 결과 (점수 높은 순)와 평균/최고 점수
        List<MockTestAttempt> results = attemptService.findSubmittedAttempts(id);
        model.addAttribute("results", results);
        model.addAttribute("averageScore", results.stream().mapToInt(MockTestAttempt::getScore).average().orElse(0));
        model.addAttribute("highestScore", results.stream().mapToInt(MockTestAttempt::getScore).max().orElse(0));
        return "admin/mock-test/detail";
    }

    // 삭제 처리
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            mockTestService.delete(id);
        } catch (BusinessException e) {
            // 응시 기록이 있는 모의고사: 삭제하지 않고 상세 화면에 안내 메시지 표시
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/mock-tests/" + id;
        }

        redirectAttributes.addFlashAttribute("successMessage", "모의고사가 삭제되었습니다.");
        return "redirect:/admin/mock-tests";
    }

    // 문항 번호와 배점 검증. 오류는 표 위에 한 번에 보여준다 (bindingResult.reject = 특정 칸이 아닌 폼 전체 오류)
    private void validateItems(MockTestForm form, BindingResult bindingResult) {
        // 숫자가 아닌 값(예: 1.5)이 들어와서 Map 에 담지 못한 경우
        boolean typeMismatch = bindingResult.getFieldErrors().stream()
                .anyMatch(error -> error.getField().startsWith("numbers") || error.getField().startsWith("points"));
        if (typeMismatch) {
            // (오류 코드를 typeMismatch 로 하면 messages.properties 의 메시지로 바뀌므로 다른 코드를 쓴다)
            bindingResult.reject("notInteger", "문항 번호와 배점은 정수로 입력해 주세요.");
            return;
        }

        List<Long> problemIds = form.getSelectedProblemIds(); // 문항 번호 순
        if (problemIds.isEmpty()) {
            bindingResult.reject("noProblem", "출제할 문제의 문항 번호를 1개 이상 입력해 주세요.");
            return;
        }

        // 문항 번호는 1번부터 빠짐없이, 중복 없이 (예: 3문제면 1, 2, 3)
        List<Integer> numbers = new ArrayList<>();
        for (Long problemId : problemIds) {
            numbers.add(form.getNumbers().get(problemId));
        }
        for (int i = 0; i < numbers.size(); i++) {
            if (numbers.get(i) != i + 1) {
                bindingResult.reject("invalidNumbers",
                        "문항 번호는 1번부터 빠짐없이, 중복 없이 입력해 주세요. (입력한 번호: " + numbers + ")");
                return;
            }
        }

        // 출제할 문항의 배점은 1~100
        Map<Long, Integer> points = form.getPoints();
        for (Long problemId : problemIds) {
            Integer point = points.get(problemId);
            if (point == null || point < 1 || point > 100) {
                bindingResult.reject("invalidPoints",
                        form.getNumbers().get(problemId) + "번 문항의 배점을 1~100 사이로 입력해 주세요.");
            }
        }
    }
}
