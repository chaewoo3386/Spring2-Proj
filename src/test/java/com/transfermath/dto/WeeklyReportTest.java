package com.transfermath.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.transfermath.dto.WeeklyReport.SubjectCount;
import com.transfermath.dto.WeeklyReport.SubjectRow;
import com.transfermath.dto.WeeklyReport.WeekStats;
import com.transfermath.entity.enums.MathSubject;

/**
 * 주간 리포트 계산 테스트 (DB 없이 WeeklyReport 만 확인).
 * 한 주의 범위(월~일), 정답률, 지난주 대비 증감, [다음 주] 이동 가능 여부를 확인한다.
 */
class WeeklyReportTest {

    // 2026-11-16 은 월요일
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 16);

    private static WeekStats stats(long calculusSolve, long calculusCorrect, long attendanceDays,
                                   long mockTestCount, Long mockTestAverage) {
        return new WeekStats(Map.of(MathSubject.CALCULUS, new SubjectCount(calculusSolve, calculusCorrect)),
                attendanceDays, mockTestCount, mockTestAverage);
    }

    @ParameterizedTest(name = "{0} 이 속한 주의 월요일은 {1}")
    @CsvSource({
            "2026-11-16, 2026-11-16",   // 월요일 → 그날
            "2026-11-18, 2026-11-16",   // 수요일
            "2026-11-22, 2026-11-16",   // 일요일 → 그 주 월요일 (다음 주가 아님)
            "2026-11-23, 2026-11-23",   // 다음 월요일
            "2027-01-01, 2026-12-28"    // 해가 바뀌는 주
    })
    @DisplayName("날짜가 속한 주의 월요일을 구한다 (한 주는 월요일 ~ 일요일)")
    void mondayOf(LocalDate date, LocalDate monday) {
        assertThat(WeeklyReport.mondayOf(date)).isEqualTo(monday);
    }

    @Test
    @DisplayName("기간은 '11/16(월) ~ 11/22(일)' 처럼 표시하고, 이전 주는 지난주 월요일")
    void period() {
        WeeklyReport report = new WeeklyReport(MONDAY, WeekStats.empty(), WeekStats.empty(), MONDAY);

        assertThat(report.getWeekEnd()).isEqualTo(LocalDate.of(2026, 11, 22));
        assertThat(report.getPeriod()).isEqualTo("11/16(월) ~ 11/22(일)");
        assertThat(report.getPreviousWeek()).isEqualTo(LocalDate.of(2026, 11, 9));
    }

    @Test
    @DisplayName("이번 주에는 [다음 주]가 없고, 지난 주에는 다음 주(월요일)로 갈 수 있다")
    void nextWeek() {
        LocalDate today = LocalDate.of(2026, 11, 18); // 수요일

        WeeklyReport thisWeek = new WeeklyReport(MONDAY, WeekStats.empty(), WeekStats.empty(), today);
        WeeklyReport lastWeek = new WeeklyReport(MONDAY.minusWeeks(1), WeekStats.empty(), WeekStats.empty(), today);
        WeeklyReport futureWeek = new WeeklyReport(MONDAY.plusWeeks(1), WeekStats.empty(), WeekStats.empty(), today);

        assertThat(thisWeek.isNextAvailable()).isFalse();
        assertThat(thisWeek.getNextWeek()).isNull();
        assertThat(lastWeek.getNextWeek()).isEqualTo(MONDAY);
        assertThat(futureWeek.getNextWeek()).isNull();
    }

    @Test
    @DisplayName("풀이 수·정답 수는 과목을 합해서 세고, 정답률은 반올림한 %")
    void totals() {
        WeekStats week = new WeekStats(Map.of(
                MathSubject.CALCULUS, new SubjectCount(2, 1),
                MathSubject.LINEAR_ALGEBRA, new SubjectCount(1, 1)), 0, 0, null);

        assertThat(week.getSolveCount()).isEqualTo(3);
        assertThat(week.getCorrectCount()).isEqualTo(2);
        assertThat(week.getAccuracy()).isEqualTo(67); // 2 / 3 = 66.7% → 67%
    }

    @Test
    @DisplayName("기록이 없는 주는 모두 0이고, 풀이가 없으면 정답률은 없음(null → 화면에 '-')")
    void emptyWeek() {
        WeekStats week = WeekStats.empty();

        assertThat(week.getSolveCount()).isZero();
        assertThat(week.getAccuracy()).isNull();
        assertThat(week.getAttendanceDays()).isZero();
        assertThat(week.getMockTestCount()).isZero();
        assertThat(week.getMockTestAverage()).isNull();
    }

    @Test
    @DisplayName("지난주보다 늘면 ▲, 줄면 ▼, 같으면 '-' 이고 단위를 붙인다")
    void changes() {
        WeeklyReport report = new WeeklyReport(MONDAY,
                stats(10, 8, 3, 1, 70L),   // 그 주: 10회 풀이 80%, 출석 3일, 모의고사 1회 평균 70점
                stats(6, 6, 5, 1, 90L),    // 지난주: 6회 풀이 100%, 출석 5일, 모의고사 1회 평균 90점
                MONDAY);

        assertThat(report.getSolveChange().getText()).isEqualTo("▲ 4회");
        assertThat(report.getSolveChange().getCssClass()).isEqualTo("change-up");
        assertThat(report.getAccuracyChange().getText()).isEqualTo("▼ 20%p");
        assertThat(report.getAccuracyChange().getCssClass()).isEqualTo("change-down");
        assertThat(report.getAttendanceChange().getText()).isEqualTo("▼ 2일");
        assertThat(report.getMockTestChange().getText()).isEqualTo("-");
        assertThat(report.getMockTestChange().getCssClass()).isEqualTo("change-same");
        assertThat(report.getMockTestAverageChange().getText()).isEqualTo("▼ 20점");
    }

    @Test
    @DisplayName("한쪽 주에 풀이·제출이 없으면 정답률·평균 점수는 비교하지 않는다 (증감 표시 없음)")
    void notComparable() {
        WeeklyReport report = new WeeklyReport(MONDAY, stats(4, 2, 1, 1, 80L), WeekStats.empty(), MONDAY);

        assertThat(report.getSolveChange().getText()).isEqualTo("▲ 4회"); // 풀이 수는 0회와 비교
        assertThat(report.getAccuracyChange().getText()).isEmpty();
        assertThat(report.getMockTestAverageChange().getText()).isEmpty();
    }

    @Test
    @DisplayName("과목별 표에는 풀지 않은 과목도 4과목 모두 나온다 (0회, 정답률 없음)")
    void subjects() {
        WeeklyReport report = new WeeklyReport(MONDAY, stats(4, 3, 0, 0, null), stats(2, 2, 0, 0, null), MONDAY);

        assertThat(report.getSubjects()).extracting(SubjectRow::getSubject)
                .containsExactly(MathSubject.values());

        SubjectRow calculus = report.getSubjects().get(0);
        assertThat(calculus.getCurrent().getSolveCount()).isEqualTo(4);
        assertThat(calculus.getCurrent().getAccuracy()).isEqualTo(75);
        assertThat(calculus.getPrevious().getAccuracy()).isEqualTo(100);
        assertThat(calculus.getSolveChange().getText()).isEqualTo("▲ 2회");
        assertThat(calculus.getAccuracyChange().getText()).isEqualTo("▼ 25%p");

        SubjectRow linearAlgebra = report.getSubjects().get(2);
        assertThat(linearAlgebra.getCurrent().getSolveCount()).isZero();
        assertThat(linearAlgebra.getCurrent().getAccuracy()).isNull();
        assertThat(linearAlgebra.getSolveChange().getText()).isEqualTo("-");
    }
}
