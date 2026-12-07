package com.transfermath.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.transfermath.entity.Attendance;
import com.transfermath.entity.enums.UserRole;

/**
 * Attendance Entity 저장/조회용 Repository.
 */
public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    // 해당 날짜에 이미 출석했는지 확인 (출석 체크 버튼을 누를 때 사용)
    boolean existsByUserIdAndAttendanceDate(Long userId, LocalDate attendanceDate);

    // 기간 내 출석 기록 (날짜 오름차순). 월별 출석 달력에서 사용
    // Between 은 시작일과 종료일을 모두 포함한다 (예: 9/1 ~ 9/30)
    List<Attendance> findByUserIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
            Long userId, LocalDate startDate, LocalDate endDate);

    // 총 출석 일수
    long countByUserId(Long userId);

    // 출석한 날짜만 조회 (연속 출석 일수 계산용)
    // Entity 전체가 아니라 날짜 컬럼 하나만 필요하므로 JPQL 로 직접 작성했다
    @Query("select a.attendanceDate from Attendance a where a.user.id = :userId")
    List<LocalDate> findAttendanceDatesByUserId(@Param("userId") Long userId);

    // ===== 관리자 화면 =====

    // 그날 출석 기록 전체 (날짜별 출석 현황)
    List<Attendance> findByAttendanceDate(LocalDate attendanceDate);

    // 그날 출석한 회원 수 (권한별). UserRole : 연관된 user 의 role 로 조건을 건다 (user.role)
    long countByAttendanceDateAndUserRole(LocalDate attendanceDate, UserRole role);

    // 회원의 가장 최근 출석
    Optional<Attendance> findTopByUserIdOrderByAttendanceDateDesc(Long userId);

    // ===== 주간 리포트 =====

    // 기간 내 출석 일수 (시작일과 종료일 포함, 예: 월요일 ~ 일요일)
    long countByUserIdAndAttendanceDateBetween(Long userId, LocalDate startDate, LocalDate endDate);

    // ===== 회원 탈퇴 =====

    // 회원의 출석 기록 전체 삭제
    void deleteByUserId(Long userId);
}
