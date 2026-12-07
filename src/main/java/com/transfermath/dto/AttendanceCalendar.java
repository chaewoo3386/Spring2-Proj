package com.transfermath.dto;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 월별 출석 달력 화면에 보여줄 데이터.
 *
 * weeks: 한 줄(일~토) 7칸씩 나눈 날짜 목록. 1일 앞과 말일 뒤의 빈칸은 null 이다.
 *   예) 2026년 9월 (9/1 이 화요일)
 *       [null, null, 1, 2, 3, 4, 5]
 *       [6, 7, 8, 9, 10, 11, 12]
 *       ...
 *       [27, 28, 29, 30, null, null, null]
 */
@Getter
public class AttendanceCalendar {

    private final YearMonth month;
    private final List<List<Day>> weeks = new ArrayList<>();
    private final int attendedCount;     // 이 달의 출석 일수
    private final boolean nextAvailable; // 다음 달로 이동할 수 있는지 (이번 달 이후로는 이동하지 않는다)

    public AttendanceCalendar(YearMonth month, Set<LocalDate> attendedDates, LocalDate today) {
        this.month = month;
        this.nextAvailable = month.isBefore(YearMonth.from(today));

        List<Day> week = new ArrayList<>();
        int count = 0;

        // 1일이 무슨 요일인지에 따라 앞쪽을 빈칸으로 채운다 (일요일부터 시작)
        // getValue(): 월=1, 화=2, ... 토=6, 일=7 → % 7 하면 일=0, 월=1, ... 토=6
        int blanks = month.atDay(1).getDayOfWeek().getValue() % 7;
        for (int i = 0; i < blanks; i++) {
            week.add(null);
        }

        for (int dayOfMonth = 1; dayOfMonth <= month.lengthOfMonth(); dayOfMonth++) {
            LocalDate date = month.atDay(dayOfMonth);
            boolean attended = attendedDates.contains(date);
            if (attended) {
                count++;
            }
            week.add(new Day(dayOfMonth, attended, date.equals(today)));

            if (week.size() == 7) { // 토요일까지 채웠으면 다음 줄로
                weeks.add(week);
                week = new ArrayList<>();
            }
        }

        // 마지막 줄의 남은 칸을 빈칸으로 채운다
        if (!week.isEmpty()) {
            while (week.size() < 7) {
                week.add(null);
            }
            weeks.add(week);
        }

        this.attendedCount = count;
    }

    public YearMonth getPreviousMonth() {
        return month.minusMonths(1);
    }

    public YearMonth getNextMonth() {
        return month.plusMonths(1);
    }

    /** 달력의 한 칸 (하루) */
    @Getter
    @RequiredArgsConstructor
    public static class Day {
        private final int dayOfMonth;
        private final boolean attended; // 출석한 날
        private final boolean today;    // 오늘
    }
}
