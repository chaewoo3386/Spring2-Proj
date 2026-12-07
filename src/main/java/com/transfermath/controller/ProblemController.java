package com.transfermath.controller;

import org.springframework.data.domain.Page;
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

import com.transfermath.dto.LoginUser;
import com.transfermath.dto.form.SolveRequest;
import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.service.ProblemService;
import com.transfermath.service.SolveService;
import com.transfermath.service.WrongAnswerService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 학생 문제풀이 (문제 목록, 문제 풀기, 결과 확인). 로그인 필요.
 * 정답과 해설은 결과 화면에 바로 보여주지 않고, 해설 모음(ExplanationController)에서 따로 본다.
 */
@Controller
@RequestMapping("/problems")
@RequiredArgsConstructor
public class ProblemController {

    private final ProblemService problemService;
    private final SolveService solveService;
    private final WrongAnswerService wrongAnswerService;

    // 문제 목록 (?subject=CALCULUS 로 과목 선택, ?page=0 부터 시작)
    @GetMapping
    public String list(@RequestParam(required = false) MathSubject subject,
                       @RequestParam(defaultValue = "0") int page,
                       @AuthenticationPrincipal LoginUser loginUser,
                       Model model) {
        Page<Problem> problemPage = problemService.findPage(subject, page);

        model.addAttribute("problemPage", problemPage);
        model.addAttribute("results", solveService.findLastResults(loginUser.getId(), problemPage.getContent()));
        model.addAttribute("subjects", MathSubject.values());
        model.addAttribute("selectedSubject", subject);
        return "problem/list";
    }

    // 문제 풀기 화면 (정답/해설은 보여주지 않는다)
    @GetMapping("/{id}")
    public String solveForm(@PathVariable Long id, Model model) {
        model.addAttribute("problem", problemService.findById(id));
        model.addAttribute("solveRequest", new SolveRequest());
        return "problem/solve";
    }

    // 답 제출 → 채점 및 저장 → 결과 화면으로 이동
    @PostMapping("/{id}/solve")
    public String solve(@PathVariable Long id,
                        @Valid @ModelAttribute("solveRequest") SolveRequest request,
                        BindingResult bindingResult,
                        @AuthenticationPrincipal LoginUser loginUser,
                        Model model) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("problem", problemService.findById(id));
            return "problem/solve";
        }

        Long historyId = solveService.solve(loginUser.getId(), id, request.getAnswer());

        // 결과 화면으로 redirect: 새로고침해도 답이 다시 제출(중복 저장)되지 않는다
        return "redirect:/problems/results/" + historyId;
    }

    // 풀이 결과 (본인 기록만). 맞았는지만 보여주고, 정답과 해설은 "해설 보기" 버튼으로 해설 화면에서 본다
    @GetMapping("/results/{historyId}")
    public String result(@PathVariable Long historyId,
                         @AuthenticationPrincipal LoginUser loginUser,
                         Model model) {
        SolveHistory history = solveService.findResult(historyId, loginUser.getId());
        Problem problem = history.getProblem();

        model.addAttribute("history", history);
        model.addAttribute("problem", problem);
        model.addAttribute("attempts", solveService.findHistories(loginUser.getId(), problem.getId()));
        // 이 문제가 오답노트에 있으면 안내와 링크를 보여준다 (없으면 null)
        model.addAttribute("wrongAnswer",
                wrongAnswerService.findByUserAndProblem(loginUser.getId(), problem.getId()).orElse(null));
        return "problem/result";
    }
}
