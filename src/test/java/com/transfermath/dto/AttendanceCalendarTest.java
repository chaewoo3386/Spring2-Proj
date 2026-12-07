package com.transfermath.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * AttendanceCalendar(월별 출석 달력) 테스트. DB 를 사용하지 않는 단순 단위 테스트이다.
 * 2026년 9월 1일은 화요일, 2026년 2월 1일은 일요일, 2026년 8월 1일은 토요일이다.
 */
class AttendanceCalendarTest {

    private static final YearMonth SEPTEMBER = YearMonth.of(2026, 9);
    private static final LocalDate OCT_1 = LocalDate.of(2026, 10, 1);

    // 달력의 한 줄을 날짜 숫자로 바꾼다 (빈칸은 null)
    private List<Integer> dayNumbers(List<AttendanceCalendar.Day> week) {
        return week.stream().map(day -> day == null ? null : day.getDayOfMonth()).toList();
    }

    @Test
    @DisplayName("1일의 요일에 맞춰 앞을 빈칸으로 채우고, 한 줄에 7칸(일~토)씩 나눈다")
    void weeksOfSeptember() {
        AttendanceCalendar calendar = new AttendanceCalendar(SEPTEMBER, Set.of(), OCT_1);
        List<List<AttendanceCalendar.Day>> weeks = calendar.getWeeks();

        assertThat(weeks).hasSize(5);
        assertThat(weeks).allSatisfy(week -> assertThat(week).hasSize(7));
        assertThat(dayNumbers(weeks.get(0))).containsExactly(null, null, 1, 2, 3, 4, 5); // 9/1 화요일
        assertThat(dayNumbers(weeks.get(1))).containsExactly(6, 7, 8, 9, 10, 11, 12);
        assertThat(dayNumbers(weeks.get(4))).containsExactly(27, 28, 29, 30, null, null, null);
    }

    @Test
    @DisplayName("1일이 일요일이면 앞 빈칸이 없고, 1일이 토요일이면 6줄이 된다")
    void weeksOfOtherMonths() {
        // 2026년 2월: 1일이 일요일, 28일 → 빈칸 없이 정확히 4줄
        List<List<AttendanceCalendar.Day>> february =
                new AttendanceCalendar(YearMonth.of(2026, 2), Set.of(), OCT_1).getWeeks();
        assertThat(february).hasSize(4);
        assertThat(dayNumbers(february.get(0))).containsExactly(1, 2, 3, 4, 5, 6, 7);
        assertThat(dayNumbers(february.get(3))).containsExactly(22, 23, 24, 25, 26, 27, 28);

        // 2026년 8월: 1일이 토요일, 31일 → 6줄
        List<List<AttendanceCalendar.Day>> august =
                new AttendanceCalendar(YearMonth.of(2026, 8), Set.of(), OCT_1).getWeeks();
        assertThat(august).hasSize(6);
        assertThat(dayNumbers(august.get(0))).containsExactly(null, null, null, null, null, null, 1);
        assertThat(dayNumbers(august.get(5))).containsExactly(30, 31, null, null, null, null, null);
    }

    @Test
    @DisplayName("출석한 날과 오늘이 표시되고, 이 달의 출석 일수는 이 달의 날짜만 센다")
    void attendedAndToday() {
        Set<LocalDate> attended = Set.of(
                LocalDate.of(2026, 9, 1),
                LocalDate.of(2026, 9, 15),
                LocalDate.of(2026, 10, 1)); // 다른 달 (세지 않음)
        AttendanceCalendar calendar = new AttendanceCalendar(SEPTEMBER, attended, LocalDate.of(2026, 9, 15));

        List<AttendanceCalendar.Day> days = calendar.getWeeks().stream()
                .flatMap(List::stream).filter(Objects::nonNull).toList();

        assertThat(days).filteredOn(AttendanceCalendar.Day::isAttended)
                .extracting(AttendanceCalendar.Day::getDayOfMonth).containsExactly(1, 15);
        assertThat(days).filteredOn(AttendanceCalendar.Day::isToday)
                .extracting(AttendanceCalendar.Day::getDayOfMonth).containsExactly(15);
        assertThat(calendar.getAttendedCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("지난 달은 다음 달로 이동할 수 있고, 이번 달은 다음 달로 이동할 수 없다")
    void previousAndNextMonth() {
        AttendanceCalendar september = new AttendanceCalendar(SEPTEMBER, Set.of(), OCT_1);
        assertThat(september.getPreviousMonth()).isEqualTo(YearMonth.of(2026, 8));
        assertThat(september.getNextMonth()).isEqualTo(YearMonth.of(2026, 10));
        assertThat(september.isNextAvailable()).isTrue();

        AttendanceCalendar october = new AttendanceCalendar(YearMonth.of(2026, 10), Set.of(), OCT_1);
        assertThat(october.isNextAvailable()).isFalse();
    }
}
