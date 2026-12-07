package com.transfermath.dto;

import java.time.LocalDate;

import lombok.Builder;
import lombok.Getter;

/**
 * 관리자 회원 상세 화면에 보여줄 학습 현황.
 */
@Getter
@Builder
public class UserStudyStats {

    private final long solveCount;           // 문제 풀이 수
    private final long correctCount;         // 정답 수
    private final long wrongAnswerCount;     // 오답노트 문제 수
    private final long notReviewedCount;     // 오답노트 중 복습 전
    private final long attendanceCount;      // 총 출석 일수
    private final LocalDate lastAttendanceDate; // 최근 출석일 (출석한 적 없으면 null)

    // 정답률 (%). 풀이가 없으면 0
    public long getAccuracy() {
        return DashboardSummary.percent(correctCount, solveCount);
    }
}
