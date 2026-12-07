package com.transfermath.controller;

import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.transfermath.dto.LoginUser;
import com.transfermath.dto.form.MockTestSubmitForm;
import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.exception.MockTestTimeOverException;
import com.transfermath.service.MockTestAttemptService;
import com.transfermath.service.MockTestService;

import lombok.RequiredArgsConstructor;

/**
 * 학생 모의고사 (목록, 안내, 시험 시작, 시험 화면, 답 자동 저장, 제출, 결과, 시험 화면 이탈 기록). 로그인 필요.
 *
 *  GET  /mock-tests                       모의고사 목록
 *  GET  /mock-tests/{id}                  안내 화면 (문항 수, 제한 시간, 내 응시 기록)
 *  POST /mock-tests/{id}/start            시험 시작 → 시험 화면으로 이동
 *  GET  /mock-tests/attempts/{id}         진행 중이면 시험 화면, 제출했으면 결과 화면
 *                                         (이탈 3회가 된 진행 중 응시는 제출 처리 후 결과 화면)
 *  POST /mock-tests/attempts/{id}/answers 제출 전 답 자동 저장 (시험 화면 스크립트가 호출, {"saved": true/false} 응답)
 *  POST /mock-tests/attempts/{id}/submit  답안 제출 (채점) → 결과 화면으로 이동
 *  POST /mock-tests/attempts/{id}/leave   시험 화면 이탈 기록 (시험 화면 스크립트가 호출, 누적 횟수를 JSON 으로 응답)
 */
@Controller
@RequestMapping("/mock-tests")
@RequiredArgsConstructor
public class MockTestController {

    private final MockTestService mockTestService;
    private final MockTestAttemptService attemptService;

    // 목록
    @GetMapping
    public String list(@AuthenticationPrincipal LoginUser loginUser, Model model) {
        model.addAttribute("mockTests", mockTestService.findAll());
        model.addAttribute("bestScores", attemptService.findBestScores(loginUser.getId()));
        return "mock-test/list";
    }

    // 안내 화면
    @GetMapping("/{id}")
    public String detail(@PathVariable Long id,
                         @AuthenticationPrincipal LoginUser loginUser,
                         Model model) {
        model.addAttribute("mockTest", mockTestService.findWithProblems(id));
        model.addAttribute("attempts", attemptService.findAttempts(loginUser.getId(), id));
        model.addAttribute("inProgress", attemptService.findInProgress(loginUser.getId(), id).orElse(null));
        return "mock-test/detail";
    }

    // 시험 시작 (진행 중인 응시가 있으면 그 응시를 이어서)
    @PostMapping("/{id}/start")
    public String start(@PathVariable Long id, @AuthenticationPrincipal LoginUser loginUser) {
        Long attemptId = attemptService.start(loginUser.getId(), id);
        return "redirect:/mock-tests/attempts/" + attemptId;
    }

    // 시험 화면 또는 결과 화면
    @GetMapping("/attempts/{attemptId}")
    public String attempt(@PathVariable Long attemptId,
                          @AuthenticationPrincipal LoginUser loginUser,
                          Model model,
                          RedirectAttributes redirectAttributes) {
        MockTestAttempt attempt = attemptService.findAttempt(attemptId, loginUser.getId());
        MockTest mockTest = mockTestService.findWithProblems(attempt.getMockTest().getId());

        // 제출하지 않고 제한 시간이 지난 응시: 안내 화면으로
        if (attempt.isExpired()) {
            redirectAttributes.addFlashAttribute("errorMessage", "제한 시간이 지나 제출되지 않은 시험입니다.");
            return "redirect:/mock-tests/" + mockTest.getId();
        }

        // 이탈 횟수가 제한(3회)에 닿았는데 아직 제출되지 않은 응시: 더 풀 수 없게 지금 제출 처리하고 결과 화면으로
        // (보통은 시험 화면이 3번째 이탈 때 입력한 답으로 자동 제출한다. 그 요청이 오지 않은 경우에 해당하며,
        //  자동 저장된 답으로 채점한다)
        if (attempt.isInProgress() && attempt.isLeaveLimitReached()) {
            try {
                attemptService.submit(attemptId, loginUser.getId(), attemptService.findDraftAnswers(attempt));
            } catch (DataIntegrityViolationException e) {
                // 거의 동시에 시험 화면의 자동 제출이 먼저 처리된 경우: 그 결과를 보여준다
            }
            return "redirect:/mock-tests/attempts/" + attemptId;
        }

        model.addAttribute("attempt", attempt);
        model.addAttribute("mockTest", mockTest);

        if (attempt.isSubmitted()) {
            model.addAttribute("answers", attemptService.findAnswers(attempt));
            return "mock-test/result";
        }

        model.addAttribute("submitForm", new MockTestSubmitForm());
        model.addAttribute("draftAnswers", attemptService.findDraftAnswers(attempt)); // 자동 저장된 답을 채워서 보여준다
        model.addAttribute("leaveLimit", MockTestAttempt.MAX_LEAVE_COUNT); // 이 횟수만큼 이탈하면 자동 제출
        return "mock-test/exam";
    }

    // 제출 전 답 자동 저장. 시험 화면 스크립트가 답을 고르거나 입력할 때마다 fetch 로 시험 폼의 내용을 그대로 보낸다
    // (입력 칸 이름이 제출할 때와 같은 answers[문항ID] 이고, CSRF 토큰도 폼의 _csrf 값으로 함께 간다)
    // 응답: {"saved": 저장했는지} (제출했거나 제한 시간이 지난 응시는 false)
    @PostMapping("/attempts/{attemptId}/answers")
    @ResponseBody
    public Map<String, Boolean> saveAnswers(@PathVariable Long attemptId,
                                            @ModelAttribute MockTestSubmitForm submitForm,
                                            @AuthenticationPrincipal LoginUser loginUser) {
        return Map.of("saved", attemptService.saveDraftAnswers(attemptId, loginUser.getId(), submitForm.getAnswers()));
    }

    // 답안 제출
    @PostMapping("/attempts/{attemptId}/submit")
    public String submit(@PathVariable Long attemptId,
                         @ModelAttribute MockTestSubmitForm submitForm,
                         @AuthenticationPrincipal LoginUser loginUser,
                         RedirectAttributes redirectAttributes) {
        try {
            attemptService.submit(attemptId, loginUser.getId(), submitForm.getAnswers());
        } catch (MockTestTimeOverException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/mock-tests/" + e.getMockTestId();
        } catch (DataIntegrityViolationException e) {
            // 거의 동시에 두 번 제출된 경우: 먼저 처리된 요청이 이미 채점했다 (답안 UNIQUE 제약 위반)
            // 그대로 결과 화면으로 보낸다
        }
        return "redirect:/mock-tests/attempts/" + attemptId;
    }

    // 시험 화면 이탈 기록. 시험 화면 스크립트가 다른 탭·창으로 이동한 것을 감지하면 fetch 로 호출한다
    // (CSRF 토큰은 요청 헤더에 담아 보낸다). 응답: {"leaveCount": 누적 이탈 횟수} → 시험 화면 위의 횟수 표시에 쓴다
    @PostMapping("/attempts/{attemptId}/leave")
    @ResponseBody
    public Map<String, Integer> leave(@PathVariable Long attemptId,
                                      @AuthenticationPrincipal LoginUser loginUser) {
        return Map.of("leaveCount", attemptService.recordLeave(attemptId, loginUser.getId()));
    }
}
