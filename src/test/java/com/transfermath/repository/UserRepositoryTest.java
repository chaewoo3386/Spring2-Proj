package com.transfermath.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;

/**
 * UserRepository 테스트.
 *
 * - @DataJpaTest : JPA 관련 Bean만 띄워서 빠르게 테스트하고, 테스트가 끝나면 자동으로 롤백한다.
 *                  (테스트 데이터가 DB에 남지 않음)
 * - replace = NONE : 내장 DB(H2 등)로 바꾸지 말고 application.properties 의 Oracle DB를 그대로 사용
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestEntityManager em;

    // 테스트용 회원 생성 (권한을 지정하지 않으면 STUDENT)
    private User createUser(String loginId, String email) {
        return User.builder()
                .loginId(loginId)
                .password("test-password")
                .name("테스트학생")
                .email(email)
                .build();
    }

    @Test
    @DisplayName("회원을 저장하면 시퀀스로 PK가 생성되고, DB에서 다시 조회할 수 있다")
    void saveAndFind() {
        User saved = userRepository.save(createUser("junit_user01", "junit_user01@test.com"));
        em.flush(); // INSERT SQL 실행
        em.clear(); // 1차 캐시를 비워서 아래 조회가 실제 DB에서 SELECT 하도록 함

        User found = userRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getLoginId()).isEqualTo("junit_user01");
        assertThat(found.getName()).isEqualTo("테스트학생");
        assertThat(found.getEmail()).isEqualTo("junit_user01@test.com");
        assertThat(found.getRole()).isEqualTo(UserRole.STUDENT);
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("로그인 아이디로 회원을 조회할 수 있다")
    void findByLoginId() {
        userRepository.save(createUser("junit_user01", "junit_user01@test.com"));
        em.flush();
        em.clear();

        assertThat(userRepository.findByLoginId("junit_user01")).isPresent();
        assertThat(userRepository.findByLoginId("junit_no_such_user")).isEmpty();
    }

    @Test
    @DisplayName("로그인 아이디 / 이메일 중복 여부를 확인할 수 있다")
    void existsByLoginIdAndEmail() {
        userRepository.save(createUser("junit_user01", "junit_user01@test.com"));
        em.flush();

        assertThat(userRepository.existsByLoginId("junit_user01")).isTrue();
        assertThat(userRepository.existsByLoginId("junit_no_such_user")).isFalse();
        assertThat(userRepository.existsByEmail("junit_user01@test.com")).isTrue();
        assertThat(userRepository.existsByEmail("junit_no_such@test.com")).isFalse();
    }

    @Test
    @DisplayName("같은 로그인 아이디로 두 번 저장하면 UNIQUE 제약조건 위반 예외가 발생한다")
    void duplicateLoginIdFails() {
        userRepository.saveAndFlush(createUser("junit_user01", "junit_user01@test.com"));

        assertThatThrownBy(() ->
                userRepository.saveAndFlush(createUser("junit_user01", "junit_other@test.com")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("관리자 권한을 지정해서 저장할 수 있다")
    void saveAdmin() {
        User admin = User.builder()
                .loginId("junit_admin01")
                .password("test-password")
                .name("테스트관리자")
                .email("junit_admin01@test.com")
                .role(UserRole.ADMIN)
                .build();

        User saved = userRepository.saveAndFlush(admin);

        assertThat(saved.getRole()).isEqualTo(UserRole.ADMIN);
    }
}
