package com.transfermath.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.transfermath.entity.enums.MathSubject;

import lombok.Getter;

/**
 * 주간 리포트 (학생 주간 리포트 화면, 관리자 회원 상세 화면).
 *
 * 한 주(월요일 ~ 일요일)의 학습 기록을 지난주와 비교한다.
 * 리포트는 따로 저장하지 않고, 볼 때마다 풀이·출석·응시 기록으로 계산한다. (WeeklyReportService)
 *
 *  - 문제 풀이 수와 정답률, 과목별(4과목) 풀이 수와 정답률
 *  - 출석 일수 (7일 중)
 *  - 모의고사 제출 수와 평균 점수 (모의고사마다 총점이 다르므로 100점 만점으로 환산)
 *  - 항목마다 지난주 대비 증감 (▲ 늘어남 / ▼ 줄어듦 / - 같음)
 */
@Getter
public class WeeklyReport {

    private final LocalDate weekStart;     // 그 주 월요일
    private final WeekStats current;       // 그 주의 기록
    private final WeekStats previous;      // 지난주 기록
    private final boolean nextAvailable;   // [다음 주]로 이동할 수 있는지 (이번 주보다 앞의 주만)

    /**
     * @param weekStart 그 주 월요일
     * @param today     오늘 (한국 날짜). 이번 주 이후로는 이동하지 않는다
     */
    public WeeklyReport(LocalDate weekStart, WeekStats current, WeekStats previous, LocalDate today) {
        this.weekStart = weekStart;
        this.current = current;
        this.previous = previous;
        this.nextAvailable = weekStart.isBefore(mondayOf(today));
    }

    /** 날짜가 속한 주의 월요일 (월요일이면 그날) */
    public static LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** 그 주 일요일 */
    public LocalDate getWeekEnd() {
        return weekStart.plusDays(6);
    }

    /** [이전 주] 링크의 날짜 (지난주 월요일) */
    public LocalDate getPreviousWeek() {
        return weekStart.minusWeeks(1);
    }

    /** [다음 주] 링크의 날짜 (다음 주 월요일). 이번 주이거나 그 뒤의 주면 null (버튼을 보여주지 않는다) */
    public LocalDate getNextWeek() {
        return nextAvailable ? weekStart.plusWeeks(1) : null;
    }

    /** 기간 표시. 예) 11/16(월) ~ 11/22(일) */
    public String getPeriod() {
        return format(weekStart) + " ~ " + format(getWeekEnd());
    }

    private static String format(LocalDate date) {
        return date.getMonthValue() + "/" + date.getDayOfMonth()
                + "(" + date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN) + ")";
    }

    // ===== 지난주 대비 증감 (그 주 - 지난주) =====

    public Change getSolveChange() {
        return Change.of(current.getSolveCount(), previous.getSolveCount(), "회");
    }

    public Change getAccuracyChange() {
        return Change.of(current.getAccuracy(), previous.getAccuracy(), "%p");
    }

    public Change getAttendanceChange() {
        return Change.of(current.getAttendanceDays(), previous.getAttendanceDays(), "일");
    }

    public Change getMockTestChange() {
        return Change.of(current.getMockTestCount(), previous.getMockTestCount(), "회");
    }

    public Change getMockTestAverageChange() {
        return Change.of(current.getMockTestAverage(), previous.getMockTestAverage(), "점");
    }

    /** 과목별 표: 4과목 모두 (그 주에 풀지 않은 과목도 0으로 보여준다) */
    public List<SubjectRow> getSubjects() {
        List<SubjectRow> rows = new ArrayList<>();
        for (MathSubject subject : MathSubject.values()) {
            rows.add(new SubjectRow(subject, current.subject(subject), previous.subject(subject)));
        }
        return rows;
    }

    // 정답률 (%). 풀이가 없으면 null (화면에는 '-')
    private static Long accuracy(long correctCount, long solveCount) {
        return (solveCount == 0) ? null : DashboardSummary.percent(correctCount, solveCount);
    }

    /** 한 주의 기록 */
    @Getter
    public static class WeekStats {

        private final Map<MathSubject, SubjectCount> subjectCounts; // 과목별 풀이 수·정답 수 (푼 과목만)
        private final long attendanceDays;   // 출석 일수 (0 ~ 7)
        private final long mockTestCount;    // 제출한 모의고사 수
        private final Long mockTestAverage;  // 모의고사 평균 점수 (100점 만점 환산, 반올림). 제출이 없으면 null

        public WeekStats(Map<MathSubject, SubjectCount> subjectCounts, long attendanceDays,
                         long mockTestCount, Long mockTestAverage) {
            this.subjectCounts = new EnumMap<>(MathSubject.class);
            this.subjectCounts.putAll(subjectCounts);
            this.attendanceDays = attendanceDays;
            this.mockTestCount = mockTestCount;
            this.mockTestAverage = mockTestAverage;
        }

        /** 기록이 하나도 없는 주 */
        public static WeekStats empty() {
            return new WeekStats(Map.of(), 0, 0, null);
        }

        /** 과목의 풀이 수·정답 수 (풀지 않은 과목은 0) */
        public SubjectCount subject(MathSubject subject) {
            return subjectCounts.getOrDefault(subject, SubjectCount.NONE);
        }

        public long getSolveCount() {
            return subjectCounts.values().stream().mapToLong(SubjectCount::getSolveCount).sum();
        }

        public long getCorrectCount() {
            return subjectCounts.values().stream().mapToLong(SubjectCount::getCorrectCount).sum();
        }

        /** 정답률 (%). 풀이가 없으면 null */
        public Long getAccuracy() {
            return accuracy(getCorrectCount(), getSolveCount());
        }
    }

    /** 과목 하나의 풀이 수·정답 수 */
    @Getter
    public static class SubjectCount {

        static final SubjectCount NONE = new SubjectCount(0, 0);

        private final long solveCount;
        private final long correctCount;

        public SubjectCount(long solveCount, long correctCount) {
            this.solveCount = solveCount;
            this.correctCount = correctCount;
        }

        /** 정답률 (%). 풀이가 없으면 null */
        public Long getAccuracy() {
            return accuracy(correctCount, solveCount);
        }
    }

    /** 과목별 표의 한 줄 (그 주와 지난주) */
    @Getter
    public static class SubjectRow {

        private final MathSubject subject;
        private final SubjectCount current;
        private final SubjectCount previous;

        SubjectRow(MathSubject subject, SubjectCount current, SubjectCount previous) {
            this.subject = subject;
            this.current = current;
            this.previous = previous;
        }

        public Change getSolveChange() {
            return Change.of(current.getSolveCount(), previous.getSolveCount(), "회");
        }

        public Change getAccuracyChange() {
            return Change.of(current.getAccuracy(), previous.getAccuracy(), "%p");
        }
    }

    /**
     * 지난주 대비 증감.
     * 두 주 중 하나라도 값이 없으면(풀이가 없어 정답률이 '-' 등) 비교하지 않는다. (text 가 빈 문자열)
     */
    @Getter
    public static class Change {

        private final Long diff;    // 그 주 - 지난주 (비교할 수 없으면 null)
        private final String unit;  // 화면에 붙일 단위 (회, 일, 점, %p)

        private Change(Long diff, String unit) {
            this.diff = diff;
            this.unit = unit;
        }

        static Change of(Long current, Long previous, String unit) {
            return new Change((current == null || previous == null) ? null : current - previous, unit);
        }

        /** 화면 표시. 예) "▲ 3회", "▼ 10%p", "-" (같음), "" (비교할 수 없음) */
        public String getText() {
            if (diff == null) {
                return "";
            }
            if (diff == 0) {
                return "-";
            }
            return (diff > 0 ? "▲ " : "▼ ") + Math.abs(diff) + unit;
        }

        /** 글자 색 (style.css): 늘어나면 초록, 줄어들면 빨강, 같으면 회색 */
        public String getCssClass() {
            if (diff == null || diff == 0) {
                return "change-same";
            }
            return diff > 0 ? "change-up" : "change-down";
        }
    }
}
