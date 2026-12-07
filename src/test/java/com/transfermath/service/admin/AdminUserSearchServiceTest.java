package com.transfermath.service.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.form.UserSearchCondition;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * 관리자 회원 검색 (검색어·권한·접속 상태·정렬·한 페이지 개수)과 CSV 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 * DB 에 원래 있던 회원과 섞이지 않도록 검색어 "junit_find" 로 이 테스트의 회원만 고른다.
 */
@SpringBootTest
@Transactional
class AdminUserSearchServiceTest {

    @Autowired
    private AdminUserService adminUserService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager em;

    private User recent;   // 어제 로그인한 학생
    private User old;      // 40일 전에 로그인한 학생
    private User never;    // 한 번도 로그인하지 않은 관리자

    @BeforeEach
    void setUp() {
        recent = userRepository.save(createUser("junit_find_c", "다현", UserRole.STUDENT));
        old = userRepository.save(createUser("junit_find_a", "가람", UserRole.STUDENT));
        never = userRepository.save(createUser("junit_find_b", "나래", UserRole.ADMIN));
        userRepository.updateLastLoginAt(recent.getId(), LocalDateTime.now().minusDays(1));
        userRepository.updateLastLoginAt(old.getId(), LocalDateTime.now().minusDays(40));
        em.flush();
        em.clear();
    }

    private User createUser(String loginId, String name, UserRole role) {
        return User.builder()
                .loginId(loginId).password("test-password").name(name)
                .email(loginId + "@mail.test").role(role).build();
    }

    private UserSearchCondition condition(String q) {
        UserSearchCondition condition = new UserSearchCondition();
        condition.setQ(q);
        return condition;
    }

    private List<String> loginIds(Page<User> page) {
        return page.getContent().stream().map(User::getLoginId).toList();
    }

    @Test
    @DisplayName("검색어는 아이디·이름·이메일 어디에 있어도 찾는다 (대소문자 구분 없음)")
    void keywordMatchesLoginIdNameEmail() {
        assertThat(loginIds(adminUserService.search(condition("JUNIT_FIND_A"), 0))).containsExactly("junit_find_a");
        assertThat(loginIds(adminUserService.search(condition("나래"), 0))).contains("junit_find_b");
        assertThat(loginIds(adminUserService.search(condition("find_c@mail.test"), 0))).containsExactly("junit_find_c");
    }

    @Test
    @DisplayName("검색어의 % _ 는 글자 그대로 찾는다")
    void keywordEscapesWildcards() {
        userRepository.save(createUser("junit_find_pct", "백퍼%센트", UserRole.STUDENT));

        List<User> found = adminUserService.search(condition("퍼%센"), 0).getContent();
        assertThat(found).extracting(User::getLoginId).containsExactly("junit_find_pct");
        // "%" 하나만 검색해도 모든 회원이 아니라 이름에 %가 있는 회원만 나온다
        assertThat(adminUserService.search(condition("%"), 0).getContent())
                .allSatisfy(u -> assertThat(u.getLoginId() + u.getName() + u.getEmail()).contains("%"));
    }

    @Test
    @DisplayName("권한으로 거른다")
    void roleFilter() {
        UserSearchCondition condition = condition("junit_find");
        condition.setRole(UserRole.ADMIN);
        assertThat(loginIds(adminUserService.search(condition, 0))).containsExactly("junit_find_b");

        condition.setRole(UserRole.STUDENT);
        assertThat(loginIds(adminUserService.search(condition, 0))).containsExactlyInAnyOrder("junit_find_a", "junit_find_c");
    }

    @Test
    @DisplayName("최근 7일 안에 접속 / 30일 넘게 접속 안 함 (한 번도 로그인하지 않은 회원 포함)")
    void activityFilter() {
        UserSearchCondition condition = condition("junit_find");
        condition.setActivity(UserSearchCondition.Activity.RECENT);
        assertThat(loginIds(adminUserService.search(condition, 0))).containsExactly("junit_find_c");

        condition.setActivity(UserSearchCondition.Activity.INACTIVE);
        assertThat(loginIds(adminUserService.search(condition, 0))).containsExactlyInAnyOrder("junit_find_a", "junit_find_b");
    }

    @Test
    @DisplayName("정렬: 최근 가입 순(기본), 오래된 가입 순, 이름 순, 최근 접속 순(접속 기록 없는 회원은 맨 뒤)")
    void sortOrders() {
        UserSearchCondition condition = condition("junit_find");
        assertThat(loginIds(adminUserService.search(condition, 0))).containsExactly("junit_find_b", "junit_find_a", "junit_find_c");

        condition.setSort(UserSearchCondition.SortOrder.OLDEST);
        assertThat(loginIds(adminUserService.search(condition, 0))).containsExactly("junit_find_c", "junit_find_a", "junit_find_b");

        condition.setSort(UserSearchCondition.SortOrder.NAME);
        assertThat(loginIds(adminUserService.search(condition, 0))).containsExactly("junit_find_a", "junit_find_b", "junit_find_c");

        condition.setSort(UserSearchCondition.SortOrder.LAST_LOGIN);
        assertThat(loginIds(adminUserService.search(condition, 0))).containsExactly("junit_find_c", "junit_find_a", "junit_find_b");
    }

    @Test
    @DisplayName("한 페이지 개수는 10·20·50 중 하나만 쓰고, 다른 값이면 10개")
    void pageSize() {
        UserSearchCondition condition = new UserSearchCondition();
        condition.setSize(20);
        assertThat(adminUserService.search(condition, 0).getSize()).isEqualTo(20);
        condition.setSize(7);
        assertThat(adminUserService.search(condition, 0).getSize()).isEqualTo(10);
        condition.setSize(100000);
        assertThat(adminUserService.search(condition, 0).getSize()).isEqualTo(10);
    }

    @Test
    @DisplayName("아주 큰 페이지 번호나 음수여도 오류 없이 빈 페이지 / 첫 페이지")
    void extremePages() {
        UserSearchCondition condition = condition("junit_find");
        condition.setSize(50);
        assertThat(adminUserService.search(condition, Integer.MAX_VALUE).getContent()).isEmpty();
        assertThat(adminUserService.search(condition, -5).getNumber()).isZero();
    }

    @Test
    @DisplayName("CSV: BOM 과 머리줄, 검색 조건에 맞는 회원만, 접속 기록이 없으면 빈 칸")
    void exportCsv() {
        UserSearchCondition condition = condition("junit_find");
        condition.setRole(UserRole.STUDENT);
        condition.setSort(UserSearchCondition.SortOrder.NAME);

        String csv = adminUserService.exportCsv(condition);
        String[] lines = csv.split("\r\n");

        assertThat(csv).startsWith("﻿번호,아이디,이름,이메일,권한,가입일,마지막 접속");
        assertThat(lines).hasSize(3); // 머리줄 + 학생 2명
        assertThat(lines[1]).startsWith(old.getId() + ",junit_find_a,가람,junit_find_a@mail.test,학생,");
        assertThat(lines[2]).contains("junit_find_c");

        condition.setRole(UserRole.ADMIN);
        assertThat(adminUserService.exportCsv(condition).split("\r\n")[1]).endsWith(",관리자," // 권한
                + adminUserService.findById(never.getId()).getCreatedAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                + ","); // 마지막 접속 빈 칸
    }

    @Test
    @DisplayName("CSV 칸: 쉼표·따옴표는 따옴표로 감싸고, = + - @ 로 시작하면 앞에 ' 를 붙인다")
    void csvCell() {
        assertThat(AdminUserService.csvCell("홍길동")).isEqualTo("홍길동");
        assertThat(AdminUserService.csvCell("김,철수")).isEqualTo("\"김,철수\"");
        assertThat(AdminUserService.csvCell("별명\"짱\"")).isEqualTo("\"별명\"\"짱\"\"\"");
        assertThat(AdminUserService.csvCell("=HYPERLINK(\"x\")")).isEqualTo("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(AdminUserService.csvCell("+82")).isEqualTo("'+82");
        assertThat(AdminUserService.csvCell("@admin")).isEqualTo("'@admin");
        assertThat(AdminUserService.csvCell(null)).isEmpty();
    }
}
