package com.transfermath.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;

import jakarta.persistence.LockModeType;

/**
 * User Entity 저장/조회용 Repository.
 * save, findById, findAll, delete 등 기본 메서드는 JpaRepository가 제공한다.
 * 아래 메서드는 이름 규칙에 따라 Spring Data JPA가 SQL을 자동으로 만들어 준다.
 *
 * JpaSpecificationExecutor : 검색 조건(검색어, 권한, 접속 상태)을 골라 쓰는 관리자 회원 검색에 사용한다.
 *   조건마다 메서드를 만들면 조합 수만큼 메서드가 늘어나므로, 조건을 Specification 으로 만들어 넘긴다 (AdminUserService)
 */
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    // 로그인 아이디로 회원 조회 (로그인 기능에서 사용)
    Optional<User> findByLoginId(String loginId);

    // 로그인 아이디 / 이메일 중복 확인 (회원가입 기능에서 사용)
    boolean existsByLoginId(String loginId);

    boolean existsByEmail(String email);

    // 마지막 로그인 시각 기록 (로그인 성공 시 LoginService 가 호출)
    // UPDATE 문을 바로 실행하므로 수정 시각(updated_at)은 바뀌지 않는다
    @Modifying
    @Query("update User u set u.lastLoginAt = :time where u.id = :id")
    int updateLastLoginAt(@Param("id") Long id, @Param("time") LocalDateTime time);

    // ===== 관리자 화면 =====

    // 회원 검색: 아이디 또는 이름에 검색어가 들어간 회원 (대소문자 구분 없음, 페이지 단위)
    // WHERE UPPER(login_id) LIKE UPPER('%검색어%') OR UPPER(name) LIKE UPPER('%검색어%')
    Page<User> findByLoginIdContainingIgnoreCaseOrNameContainingIgnoreCase(
            String loginId, String name, Pageable pageable);

    // 권한별 회원 수
    long countByRole(UserRole role);

    // 최근 가입한 회원 5명
    List<User> findTop5ByOrderByIdDesc();

    // 권한별 회원 목록 (이름 순). 출석 현황에서 전체 학생 목록으로 사용
    List<User> findByRoleOrderByNameAscIdAsc(UserRole role);

    // ===== 마지막 관리자 보호 =====

    // 이 회원 말고 같은 권한의 회원이 있는지 (다른 관리자가 있는지 확인)
    boolean existsByRoleAndIdNot(UserRole role, Long id);

    // 권한별 회원을 잠그면서 조회 (SELECT ... FOR UPDATE, 잠금은 트랜잭션이 끝날 때 풀린다)
    // 탈퇴와 권한 변경이 동시에 들어와도 차례로 처리되게 해서, 관리자가 모두 없어지는 일을 막는다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<User> findWithLockByRole(UserRole role);

    // 회원 1명을 잠그면서 조회 (SELECT ... FOR UPDATE, 잠금은 트랜잭션이 끝날 때 풀린다)
    // 같은 회원의 문제 채점이 동시에 들어와도 차례로 처리되게 한다 (SolveService.solve)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findWithLockById(Long id);
}
