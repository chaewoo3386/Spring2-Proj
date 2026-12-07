package com.transfermath;

import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import com.transfermath.dto.LoginUser;

/**
 * 테스트용 로그인 도우미.
 *
 * Spring Security 는 로그인에 성공하면 로그인 정보(SecurityContext)를 세션에 저장한다.
 * 테스트마다 로그인 화면으로 로그인하는 대신, 같은 형태의 정보를 세션에 직접 넣어서 "로그인한 상태"를 만든다.
 *   MockHttpSession session = new MockHttpSession();
 *   TestLogin.login(session, LoginUser.from(user));
 *   mockMvc.perform(get("/mypage").session(session))
 */
public final class TestLogin {

    private TestLogin() {
    }

    public static void login(MockHttpSession session, LoginUser loginUser) {
        loginUser.eraseCredentials(); // 실제 로그인처럼 비밀번호 해시는 지운다

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(loginUser, null, loginUser.getAuthorities()));
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
    }
}
