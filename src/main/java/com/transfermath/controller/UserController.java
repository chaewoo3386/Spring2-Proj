package com.transfermath.controller;

import java.util.Objects;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.transfermath.dto.LoginUser;
import com.transfermath.dto.form.SignupRequest;
import com.transfermath.exception.BusinessException;
import com.transfermath.service.UserService;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 회원 관련 요청 처리 (로그인 화면, 회원가입, 내 정보, 회원 탈퇴).
 */
@Controller
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    // 로그인 화면
    // 로그인 처리(POST /login)와 로그아웃(POST /logout)은 Spring Security 가 한다. (SecurityConfig 참고)
    // 화면에 보여줄 안내는 주소의 파라미터로 구분한다.
    //  - /login?error   : 아이디 또는 비밀번호가 맞지 않음
    //  - /login?expired : 권한이 바뀌어 로그아웃됨
    @GetMapping("/login")
    public String loginForm() {
        return "user/login";
    }

    // 회원가입 화면 (빈 폼)
    @GetMapping("/signup")
    public String signupForm(@ModelAttribute("signupRequest") SignupRequest request) {
        return "user/signup";
    }

    // 회원가입 처리
    // @Valid : SignupRequest 의 검증 규칙 확인, 결과는 bindingResult 에 담긴다
    @PostMapping("/signup")
    public String signup(@Valid @ModelAttribute("signupRequest") SignupRequest request,
                         BindingResult bindingResult,
                         RedirectAttributes redirectAttributes) {

        // 비밀번호와 비밀번호 확인이 같은지 확인
        if (!Objects.equals(request.getPassword(), request.getPasswordConfirm())) {
            bindingResult.rejectValue("passwordConfirm", "mismatch", "비밀번호가 일치하지 않습니다.");
        }

        // 입력값에 문제가 있으면 입력한 값과 오류 메시지를 가진 채로 가입 화면을 다시 보여준다
        if (bindingResult.hasErrors()) {
            return "user/signup";
        }

        try {
            userService.signup(request);
        } catch (BusinessException e) {
            // 아이디/이메일 중복: 해당 입력칸 아래에 메시지 표시
            bindingResult.rejectValue(e.getField(), "duplicate", e.getMessage());
            return "user/signup";
        }

        // 저장 성공: 새로고침 시 중복 가입을 막기 위해 redirect 하고, 완료 메시지는 한 번만 전달(flash)
        redirectAttributes.addFlashAttribute("successMessage", "회원가입이 완료되었습니다. 로그인해 주세요.");
        return "redirect:/login";
    }

    // 내 정보 (로그인 필요 - Spring Security 가 로그인 여부를 먼저 확인한다)
    // @AuthenticationPrincipal : Spring Security 가 보관 중인 로그인 회원 정보(LoginUser)를 받는다
    @GetMapping("/mypage")
    public String myPage(@AuthenticationPrincipal LoginUser loginUser, Model model) {
        model.addAttribute("loginUser", loginUser);
        return "user/mypage";
    }

    // 회원 탈퇴 화면 (삭제되는 기록 안내 + 비밀번호 확인, 마지막 관리자에게는 탈퇴 불가 안내)
    @GetMapping("/mypage/withdraw")
    public String withdrawForm(@AuthenticationPrincipal LoginUser loginUser, Model model) {
        model.addAttribute("lastAdmin", userService.isLastAdmin(loginUser.getId()));
        return "user/withdraw";
    }

    // 회원 탈퇴 처리
    @PostMapping("/mypage/withdraw")
    public String withdraw(@AuthenticationPrincipal LoginUser loginUser,
                           @RequestParam(defaultValue = "") String password,
                           HttpServletRequest request,
                           Model model) throws ServletException {
        try {
            userService.withdraw(loginUser.getId(), password);
        } catch (BusinessException e) {
            // 탈퇴하지 않고 탈퇴 화면에 오류 메시지 표시
            model.addAttribute("lastAdmin", userService.isLastAdmin(loginUser.getId()));
            model.addAttribute("errorMessage", e.getMessage());
            return "user/withdraw";
        }

        // 지금 브라우저도 로그아웃한다 (Spring Security 의 로그아웃 처리: 로그인 정보 삭제 + 세션 삭제)
        request.logout();
        return "redirect:/?withdrawn";
    }
}
