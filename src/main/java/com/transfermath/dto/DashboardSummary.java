package com.transfermath.dto;

import lombok.Builder;
import lombok.Getter;

/**
 * 관리자 대시보드에 보여줄 요약 숫자.
 */
@Getter
@Builder
public class DashboardSummary {

    private final long studentCount;          // 학생 수
    private final long adminCount;            // 관리자 수
    private final long problemCount;          // 문제 수
    private final long mockTestCount;         // 모의고사 수
    private final long todayAttendanceCount;  // 오늘 출석한 학생 수
    private final long todaySolveCount;       // 오늘 문제 풀이 수
    private final long todayCorrectCount;     // 오늘 문제 풀이 중 정답 수
    private final long todayMockTestSubmitCount; // 오늘 모의고사 제출 수
    private final long pendingReportCount;    // 처리를 기다리는 문제 오류 신고 수

    // 오늘 출석률 (%). 학생이 없으면 0
    public long getTodayAttendanceRate() {
        return percent(todayAttendanceCount, studentCount);
    }

    // 오늘 정답률 (%). 풀이가 없으면 0
    public long getTodayAccuracy() {
        return percent(todayCorrectCount, todaySolveCount);
    }

    // 백분율 (반올림). 예) 2 / 3 → 67
    static long percent(long part, long total) {
        return (total == 0) ? 0 : Math.round(part * 100.0 / total);
    }
}
