package com.transfermath.dto;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;

import lombok.EqualsAndHashCode;
import lombok.Getter;

/**
 * 로그인한 회원 정보 (Spring Security 의 로그인 사용자 객체).
 *
 * - 로그인할 때: LoginService 가 DB 의 회원으로 이 객체를 만들고,
 *   Spring Security 가 입력한 비밀번호와 password(BCrypt 해시)를 비교한다.
 * - 로그인한 뒤: Spring Security 가 이 객체를 세션에 보관하고,
 *   Controller 에서는 @AuthenticationPrincipal LoginUser loginUser 로 꺼내 쓴다.
 *
 * User Entity 를 그대로 쓰지 않고 화면과 기능에 필요한 값만 담는다.
 * 비밀번호 해시는 로그인 확인이 끝나면 지운다(eraseCredentials). 세션에 남기지 않기 위해서다.
 * (UserDetails 는 Serializable 이므로 세션에 저장할 수 있다)
 */
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true) // 회원 번호가 같으면 같은 로그인 사용자로 본다
public class LoginUser implements UserDetails, CredentialsContainer {

    @EqualsAndHashCode.Include
    private final Long id;
    private final String loginId;
    private final String name;
    private final UserRole role;
    private String password; // BCrypt 해시. 로그인 확인 후에는 null

    public LoginUser(Long id, String loginId, String name, UserRole role, String password) {
        this.id = id;
        this.loginId = loginId;
        this.name = name;
        this.role = role;
        this.password = password;
    }

    public static LoginUser from(User user) {
        return new LoginUser(user.getId(), user.getLoginId(), user.getName(), user.getRole(), user.getPassword());
    }

    // 관리자 여부 (Thymeleaf 에서는 ${loginUser.admin} 으로 사용)
    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }

    // ===== Spring Security 가 사용하는 메서드 (UserDetails) =====

    // 로그인 아이디
    @Override
    public String getUsername() {
        return loginId;
    }

    // 권한 목록. "ROLE_" 를 붙이는 것이 Spring Security 규칙이다
    // (SecurityConfig 의 hasRole("ADMIN") 은 "ROLE_ADMIN" 권한이 있는지 확인한다)
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    // 로그인 확인이 끝나면 Spring Security 가 호출한다 → 비밀번호 해시를 지운다
    @Override
    public void eraseCredentials() {
        this.password = null;
    }
}
