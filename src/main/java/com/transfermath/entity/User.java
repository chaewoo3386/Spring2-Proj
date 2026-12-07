package com.transfermath.entity;

import java.time.LocalDateTime;

import com.transfermath.entity.enums.UserRole;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원(학생/관리자) Entity.
 *
 * Oracle에서 USER는 예약어라 테이블 이름으로 쓸 수 없으므로 USERS 테이블에 매핑한다.
 * 로그인 아이디와 이메일은 중복될 수 없다. (UNIQUE 제약조건)
 * 가입 시각/수정 시각(created_at, updated_at)은 BaseTimeEntity 에서 물려받는다.
 */
@Entity
@Table(name = "users", uniqueConstraints = {
        @UniqueConstraint(name = "uk_users_login_id", columnNames = "login_id"),
        @UniqueConstraint(name = "uk_users_email", columnNames = "email")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자 (외부에서 new User() 사용 금지)
public class User extends BaseTimeEntity {

    // PK: Oracle 시퀀스 USERS_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "users_seq_generator")
    @SequenceGenerator(name = "users_seq_generator", sequenceName = "users_seq", allocationSize = 1)
    @Column(name = "user_id")
    private Long id;

    // 로그인 아이디
    @Column(name = "login_id", nullable = false, length = 50)
    private String loginId;

    // 비밀번호: BCrypt 로 암호화한 값(60자)을 저장한다. 원래 비밀번호는 저장하지 않는다 (UserService.signup)
    @Column(nullable = false, length = 100)
    private String password;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, length = 100)
    private String email;

    // 권한: 숫자(0, 1)가 아니라 문자열("STUDENT")로 저장
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    // 마지막으로 로그인한 시각 (한 번도 로그인하지 않았으면 null)
    // 관리자 회원 목록에서 접속 상태(최근 접속 / 오래 접속 안 함)로 거르거나 정렬할 때 쓴다.
    // 로그인할 때 UserRepository.updateLastLoginAt 으로만 바꾼다 (수정 시각 updated_at 은 바뀌지 않음)
    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    // User.builder().loginId("...").password("...").name("...").email("...").build() 형태로 생성
    @Builder
    public User(String loginId, String password, String name, String email, UserRole role) {
        this.loginId = loginId;
        this.password = password;
        this.name = name;
        this.email = email;
        this.role = (role != null) ? role : UserRole.STUDENT; // 권한을 지정하지 않으면 학생
    }

    // 권한 변경 (관리자 회원 관리 화면에서 사용). 변경 감지로 UPDATE 된다
    public void changeRole(UserRole role) {
        this.role = role;
    }
}
