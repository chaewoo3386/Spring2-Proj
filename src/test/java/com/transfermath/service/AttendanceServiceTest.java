package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.AttendanceCalendar;
import com.transfermath.entity.Attendance;
import com.transfermath.entity.User;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.UserRepository;

/**
 * AttendanceService(출석체크) 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 * 출석 체크는 항상 "오늘" 날짜로 저장되므로, 지난 출석 기록은 Repository 로 직접 저장해서 준비한다.
 */
@SpringBootTest
@Transactional
class AttendanceServiceTest {

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private UserRepository userRepository;

    private User student;
    private User otherStudent;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_attend_svc01"));
        otherStudent = userRepository.save(createUser("junit_attend_svc02"));
        today = attendanceService.today();
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("테스트학생")
                .email(loginId + "@test.com").build();
    }

    // 지난 날짜의 출석 기록을 직접 저장한다
    private void attend(User user, LocalDate date) {
        attendanceRepository.save(Attendance.builder().user(user).attendanceDate(date).build());
    }

    // ===== 출석 체크 =====

    @Test
    @DisplayName("오늘 처음 출석 체크하면 오늘 날짜로 저장된다")
    void checkIn() {
        assertThat(attendanceService.hasCheckedInToday(student.getId())).isFalse();

        boolean checkedIn = attendanceService.checkIn(student.getId());

        assertThat(checkedIn).isTrue();
        assertThat(attendanceService.hasCheckedInToday(student.getId())).isTrue();
        assertThat(attendanceRepository.existsByUserIdAndAttendanceDate(student.getId(), today)).isTrue();
    }

    @Test
    @DisplayName("오늘 이미 출석했으면 다시 저장하지 않는다 (하루 1번)")
    void checkInTwice() {
        attendanceService.checkIn(student.getId());

        boolean secondCheckIn = attendanceService.checkIn(student.getId());

        assertThat(secondCheckIn).isFalse();
        assertThat(attendanceService.countAll(student.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 회원의 출석은 내 출석에 영향을 주지 않는다")
    void otherUserDoesNotAffect() {
        attendanceService.checkIn(otherStudent.getId());

        assertThat(attendanceService.hasCheckedInToday(student.getId())).isFalse();
        assertThat(attendanceService.checkIn(student.getId())).isTrue();
        assertThat(attendanceService.countAll(student.getId())).isEqualTo(1);
    }

    // ===== 연속 출석 =====

    @Test
    @DisplayName("연속 출석 계산: 오늘 출석했으면 오늘부터, 아직 안 했으면 어제부터 센다")
    void countStreakRule() {
        LocalDate sep10 = LocalDate.of(2026, 9, 10);
        Set<LocalDate> sep7to9 = Set.of(LocalDate.of(2026, 9, 7), LocalDate.of(2026, 9, 8), LocalDate.of(2026, 9, 9));

        // 오늘(9/10) 아직 출석 전: 어제까지 3일 연속 → 3
        assertThat(AttendanceService.countStreak(sep7to9, sep10)).isEqualTo(3);

        // 오늘(9/10)도 출석: 4
        Set<LocalDate> sep7to10 = Set.of(LocalDate.of(2026, 9, 7), LocalDate.of(2026, 9, 8),
                LocalDate.of(2026, 9, 9), sep10);
        assertThat(AttendanceService.countStreak(sep7to10, sep10)).isEqualTo(4);

        // 어제(9/9)를 빠짐: 연속이 끊김 → 0
        Set<LocalDate> sep7to8 = Set.of(LocalDate.of(2026, 9, 7), LocalDate.of(2026, 9, 8));
        assertThat(AttendanceService.countStreak(sep7to8, sep10)).isZero();

        // 오늘만 출석 (이전은 끊김): 1
        assertThat(AttendanceService.countStreak(Set.of(LocalDate.of(2026, 9, 1), sep10), sep10)).isEqualTo(1);

        // 출석 기록 없음: 0
        assertThat(AttendanceService.countStreak(Set.of(), sep10)).isZero();
    }

    @Test
    @DisplayName("연속 출석 일수: DB 의 출석 기록으로 계산하고, 오늘 출석하면 1 늘어난다")
    void countStreakFromDb() {
        attend(student, today.minusDays(1));
        attend(student, today.minusDays(2));
        attend(student, today.minusDays(3));
        attend(student, today.minusDays(5));      // 4일 전이 빠져서 여기부터는 연속이 아님
        attend(otherStudent, today.minusDays(4)); // 다른 회원 (영향 없음)

        assertThat(attendanceService.countStreak(student.getId())).isEqualTo(3);

        attendanceService.checkIn(student.getId());
        assertThat(attendanceService.countStreak(student.getId())).isEqualTo(4);
        assertThat(attendanceService.countAll(student.getId())).isEqualTo(5);
    }

    // ===== 월별 달력 =====

    @Test
    @DisplayName("월별 달력에는 그 달의 내 출석만 표시된다")
    void getCalendar() {
        attend(student, LocalDate.of(2026, 8, 31));  // 8월 (제외)
        attend(student, LocalDate.of(2026, 9, 1));
        attend(student, LocalDate.of(2026, 9, 30));
        attend(student, LocalDate.of(2026, 10, 1));  // 10월 (제외)
        attend(otherStudent, LocalDate.of(2026, 9, 15)); // 다른 회원 (제외)

        AttendanceCalendar calendar = attendanceService.getCalendar(student.getId(), YearMonth.of(2026, 9));

        assertThat(calendar.getMonth()).isEqualTo(YearMonth.of(2026, 9));
        assertThat(calendar.getAttendedCount()).isEqualTo(2);
        assertThat(calendar.getWeeks().get(0).get(2).isAttended()).isTrue();  // 9/1 (화요일 칸)
        assertThat(calendar.getWeeks().get(4).get(3).isAttended()).isTrue();  // 9/30 (수요일 칸)
        assertThat(calendar.getWeeks().get(2).get(2).isAttended()).isFalse(); // 9/15 (다른 회원의 출석)
    }
}
