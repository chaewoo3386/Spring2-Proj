package com.transfermath.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.session.HttpSessionEventPublisher;

/**
 * Spring Security 설정 (로그인, 로그아웃, 페이지 접근 권한, CSRF, 비밀번호 암호화).
 *
 * 모든 요청은 Controller 에 도착하기 전에 Spring Security 의 필터를 거친다.
 *  - 로그인하지 않았는데 로그인이 필요한 페이지 → 로그인 화면으로 이동 (로그인하면 원래 페이지로 돌아온다)
 *  - 학생이 관리자 페이지(/admin/**) → 403 (templates/error/403.html)
 *  - 관리자가 학생 학습 화면(문제 풀기, 해설, 모의고사, 오답노트, 출석, 내 신고 내역, 주간 리포트) → 403
 *    (관리자는 회원 상세 화면에서 회원의 주간 리포트를 본다)
 *  - POST 요청에 CSRF 토큰이 없거나 틀림 → 403
 *    (Thymeleaf 의 th:action 폼에는 토큰이 숨은 입력칸(_csrf)으로 자동으로 들어간다)
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SessionRegistry sessionRegistry) throws Exception {
        http
                // 1. 페이지 접근 권한 (위에서부터 순서대로 확인)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/signup", "/login", "/error",            // 메인, 회원가입, 로그인, 오류 화면
                                "/css/**", "/js/**", "/favicon.ico").permitAll()         // 정적 파일
                        .requestMatchers("/admin/**").hasRole("ADMIN")                  // 관리자만 (ROLE_ADMIN 권한)
                        // 학생이 쓰는 학습 화면은 학생만 (관리자가 주소를 직접 입력해도 403)
                        // "/problems/**" 는 "/problems" 자체와 그 아래 주소(/problems/1, /problems/1/report ...)를 모두 포함한다
                        .requestMatchers("/problems/**", "/explanations/**", "/mock-tests/**",
                                "/wrong-answers/**", "/attendance/**", "/reports/**",
                                "/weekly-report/**").hasRole("STUDENT")
                        .anyRequest().authenticated())                                  // 나머지(내 정보 등)는 로그인 필요

                // 2. 로그인: 화면은 UserController(GET /login), 처리(POST /login)는 Spring Security 가 한다
                .formLogin(form -> form
                        .loginPage("/login")
                        .usernameParameter("loginId")    // 로그인 폼의 입력칸 이름 (기본값은 username)
                        .passwordParameter("password")
                        .defaultSuccessUrl("/")          // 로그인 화면에서 바로 로그인하면 메인으로 (원래 보려던 페이지가 있으면 그곳으로)
                        .failureUrl("/login?error"))     // 실패: 로그인 화면에 오류 메시지 표시

                // 3. 로그아웃: POST /logout → 세션 삭제 → 메인 화면에 안내 메시지 표시
                // 세션 쿠키도 지운다. Chrome/Edge 는 뒤로 가기에 대비해 이전 화면을 메모리에 보관(BFCache)하는데,
                // 쿠키가 그대로면 로그아웃 후 뒤로 가기를 눌렀을 때 내 정보 화면이 서버 확인 없이 다시 보인다.
                // (회원 탈퇴의 request.logout() 과 세션 만료 처리에도 같은 설정이 적용된다)
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/?logout")
                        .deleteCookies("JSESSIONID"))

                // 4. 로그인 세션 목록 관리
                // 관리자가 회원의 권한을 바꾸면 그 회원의 로그인 세션을 만료시키기 위해 세션 목록(SessionRegistry)을 쓴다.
                // (권한은 로그인할 때 세션에 저장되므로, 다시 로그인해야 바뀐 권한이 적용된다)
                .sessionManagement(session -> session
                        .maximumSessions(-1)              // 동시 로그인 수는 제한하지 않음 (세션 목록 관리 기능만 사용)
                        .sessionRegistry(sessionRegistry)
                        .expiredUrl("/login?expired"));  // 만료된 세션으로 요청하면 로그인 화면에 안내 메시지 표시

        // CSRF 방어는 기본으로 켜져 있다 (POST/PUT/DELETE 요청은 CSRF 토큰이 있어야 처리된다)
        return http.build();
    }

    /**
     * 비밀번호 암호화 (BCrypt).
     * BCrypt 는 같은 비밀번호라도 매번 다른 결과(해시)를 만들고, 원래 비밀번호로 되돌릴 수 없다.
     * 저장할 때: passwordEncoder.encode("원래 비밀번호")  (회원가입, UserService)
     * 확인할 때: 로그인 시 Spring Security 가 자동으로 passwordEncoder.matches(...) 로 비교
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // 로그인 중인 세션 목록
    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    // 세션이 끝나면(로그아웃, 시간 만료) 세션 목록에서도 지워지도록 알려준다
    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }
}
