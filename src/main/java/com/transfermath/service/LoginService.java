package com.transfermath.service;

import java.time.LocalDateTime;

import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.LoginUser;
import com.transfermath.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * 로그인 관련 서비스.
 *  1. 로그인할 때 회원 조회 (Spring Security 가 호출한다)
 *  2. 로그인 중인 세션 만료 (회원의 권한이 바뀌거나 탈퇴하면 그 회원의 로그인을 끝낸다)
 *  3. 로그인 성공 시각 기록 (관리자 회원 목록의 접속 상태)
 *
 * 로그인 흐름 (POST /login, SecurityConfig 의 formLogin)
 *  1. Spring Security 가 입력한 아이디로 loadUserByUsername() 을 호출한다.
 *  2. 돌려준 LoginUser 의 비밀번호 해시와 입력한 비밀번호를 PasswordEncoder(BCrypt)로 비교한다.
 *  3. 맞으면 로그인 성공 → LoginUser 를 세션에 보관한다.
 * 비밀번호 비교는 Spring Security 가 하므로, 여기서는 회원을 찾아서 넘겨주기만 한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoginService implements UserDetailsService {

    private final UserRepository userRepository;
    private final SessionRegistry sessionRegistry; // 로그인 중인 세션 목록 (SecurityConfig)

    @Override
    public UserDetails loadUserByUsername(String loginId) throws UsernameNotFoundException {
        return userRepository.findByLoginId(loginId)
                .map(LoginUser::from)
                // 아이디가 없을 때도 화면에는 "아이디 또는 비밀번호가 맞지 않습니다"로만 보인다 (아이디 존재 여부 노출 방지)
                .orElseThrow(() -> new UsernameNotFoundException("회원을 찾을 수 없습니다: " + loginId));
    }

    /**
     * 로그인에 성공하면 마지막 로그인 시각을 기록한다.
     * 아이디·비밀번호가 맞으면 Spring Security 가 AuthenticationSuccessEvent 를 발행하고, @EventListener 가 받는다.
     */
    @EventListener
    @Transactional
    public void recordLogin(AuthenticationSuccessEvent event) {
        if (event.getAuthentication().getPrincipal() instanceof LoginUser loginUser) {
            userRepository.updateLastLoginAt(loginUser.getId(), LocalDateTime.now());
        }
    }

    /**
     * 회원의 로그인 세션을 모두 만료시킨다. (여러 브라우저에서 로그인했을 수 있다)
     * 만료된 세션으로 다음 요청을 하면 Spring Security 가 로그인 화면(/login?expired)으로 보낸다.
     */
    public void expireAll(Long userId) {
        for (Object principal : sessionRegistry.getAllPrincipals()) {
            if (principal instanceof LoginUser loginUser && loginUser.getId().equals(userId)) {
                sessionRegistry.getAllSessions(principal, false).forEach(SessionInformation::expireNow);
            }
        }
    }
}
