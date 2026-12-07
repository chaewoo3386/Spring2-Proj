package com.transfermath.controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.transfermath.dto.LoginUser;
import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.service.ProblemService;
import com.transfermath.service.SolveService;

import lombok.RequiredArgsConstructor;

/**
 * 해설 모음 (내가 푼 문제의 정답과 해설). 로그인 필요.
 *
 * 해설은 문제 풀기 화면과 결과 화면에 보여주지 않고 이곳에 따로 모아 둔다.
 * 문제를 한 번이라도 풀어야(답을 제출해야) 그 문제의 해설을 볼 수 있다.
 * (모의고사 문항의 해설은 모의고사 결과 화면에서 볼 수 있다)
 */
@Controller
@RequestMapping("/explanations")
@RequiredArgsConstructor
public class ExplanationController {

    private final ProblemService problemService;
    private final SolveService solveService;

    // 해설 모음: 내가 푼 문제 목록 (?subject=CALCULUS 로 과목 선택, ?page=0 부터 시작)
    @GetMapping
    public String list(@RequestParam(required = false) MathSubject subject,
                       @RequestParam(defaultValue = "0") int page,
                       @AuthenticationPrincipal LoginUser loginUser,
                       Model model) {
        Page<Problem> problemPage = problemService.findSolvedPage(loginUser.getId(), subject, page);

        model.addAttribute("problemPage", problemPage);
        model.addAttribute("results", solveService.findLastResults(loginUser.getId(), problemPage.getContent()));
        model.addAttribute("subjects", MathSubject.values());
        model.addAttribute("selectedSubject", subject);
        return "explanation/list";
    }

    // 해설 보기 (정답, 해설, 내 풀이 기록). 아직 풀지 않은 문제면 문제 풀기 화면으로 보낸다
    @GetMapping("/{problemId}")
    public String detail(@PathVariable Long problemId,
                         @AuthenticationPrincipal LoginUser loginUser,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        Problem problem = problemService.findById(problemId); // 없는 문제면 404
        List<SolveHistory> attempts = solveService.findHistories(loginUser.getId(), problemId);

        if (attempts.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "문제를 먼저 풀어야 해설을 볼 수 있습니다.");
            return "redirect:/problems/" + problemId;
        }

        model.addAttribute("problem", problem);
        model.addAttribute("attempts", attempts);
        return "explanation/detail";
    }
}
