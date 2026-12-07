package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.LoginUser;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.UserRepository;

/**
 * LoginService(로그인할 때 회원 조회) 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class LoginServiceTest {

    @Autowired
    private LoginService loginService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User admin;

    @BeforeEach
    void setUp() {
        admin = userRepository.save(User.builder()
                .loginId("junit_details01").password(passwordEncoder.encode("password123"))
                .name("테스트관리자").email("junit_details01@test.com").role(UserRole.ADMIN).build());
    }

    @Test
    @DisplayName("아이디로 회원을 찾아 로그인 정보(LoginUser)를 만든다. 권한은 ROLE_ 을 붙여서 담긴다")
    void loadUserByUsername() {
        LoginUser loginUser = (LoginUser) loginService.loadUserByUsername("junit_details01");

        assertThat(loginUser.getId()).isEqualTo(admin.getId());
        assertThat(loginUser.getUsername()).isEqualTo("junit_details01");
        assertThat(loginUser.getName()).isEqualTo("테스트관리자");
        assertThat(loginUser.isAdmin()).isTrue();
        assertThat(loginUser.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_ADMIN");
        // Spring Security 가 입력한 비밀번호와 비교할 수 있도록 BCrypt 해시가 담겨 있다
        assertThat(passwordEncoder.matches("password123", loginUser.getPassword())).isTrue();
    }

    @Test
    @DisplayName("로그인 확인이 끝나면 비밀번호 해시를 지운다 (세션에 남기지 않기 위해)")
    void eraseCredentials() {
        LoginUser loginUser = (LoginUser) loginService.loadUserByUsername("junit_details01");

        loginUser.eraseCredentials();

        assertThat(loginUser.getPassword()).isNull();
    }

    @Test
    @DisplayName("없는 아이디면 UsernameNotFoundException (화면에는 '아이디 또는 비밀번호가 맞지 않습니다'로 표시)")
    void notFound() {
        assertThatThrownBy(() -> loginService.loadUserByUsername("junit_no_such_user"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
