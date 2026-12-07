package com.transfermath.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.WeeklyReport;
import com.transfermath.dto.WeeklyReport.SubjectCount;
import com.transfermath.dto.WeeklyReport.WeekStats;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestAttemptRepository.SubmittedScore;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.SolveHistoryRepository.SubjectSolveCount;

import lombok.RequiredArgsConstructor;

/**
 * 주간 리포트 계산 (학생 주간 리포트 화면, 관리자 회원 상세 화면).
 *
 * 리포트는 저장하지 않고 볼 때마다 풀이·출석·응시 기록을 집계한다. 그래서 지난 주 리포트도 언제든 볼 수 있다.
 * 한 주를 계산할 때 쿼리는 3번(과목별 풀이 수, 출석 일수, 모의고사 점수)이고, 그 주와 지난주를 계산하므로 모두 6번이다.
 * 기록을 하나씩 불러오지 않고 DB 에서 집계하므로 기록이 많아져도 쿼리 횟수는 같다.
 *
 * 날짜 기준
 *  - 한 주: 월요일 ~ 일요일
 *  - 이번 주(기본값)와 출석 날짜: 한국 시간 (AttendanceService.today)
 *  - 풀이·모의고사 제출: 서버 시각으로 저장되므로 서버 시각 기준 월요일 0시 ~ 다음 월요일 0시 전
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WeeklyReportService {

    private final SolveHistoryRepository solveHistoryRepository;
    private final AttendanceRepository attendanceRepository;
    private final MockTestAttemptRepository attemptRepository;
    private final AttendanceService attendanceService;

    /**
     * 주간 리포트: date 가 속한 주와 그 전 주의 기록을 집계해서 비교한다.
     *
     * @param userId 회원 번호
     * @param date   보고 싶은 주의 아무 날짜 (null 이면 이번 주)
     */
    public WeeklyReport getReport(Long userId, LocalDate date) {
        LocalDate today = attendanceService.today();
        LocalDate weekStart = WeeklyReport.mondayOf(date != null ? date : today);

        WeekStats current = collect(userId, weekStart);
        WeekStats previous = collect(userId, weekStart.minusWeeks(1));
        return new WeeklyReport(weekStart, current, previous, today);
    }

    // 한 주(monday ~ 일요일)의 기록 집계
    private WeekStats collect(Long userId, LocalDate monday) {
        LocalDateTime from = monday.atStartOfDay();
        LocalDateTime to = monday.plusWeeks(1).atStartOfDay(); // 다음 월요일 0시 (포함하지 않음)

        // 1. 과목별 풀이 수·정답 수
        Map<MathSubject, SubjectCount> subjects = new EnumMap<>(MathSubject.class);
        for (SubjectSolveCount row : solveHistoryRepository.countSolvesBySubject(userId, from, to)) {
            subjects.put(row.getSubject(), new SubjectCount(row.getSolveCount(), row.getCorrectCount()));
        }

        // 2. 출석 일수 (출석 날짜는 한국 날짜로 저장되어 있다)
        long attendanceDays = attendanceRepository.countByUserIdAndAttendanceDateBetween(userId, monday, monday.plusDays(6));

        // 3. 모의고사 제출 수와 평균 점수
        List<SubmittedScore> scores = attemptRepository.findSubmittedScores(userId, from, to);
        return new WeekStats(subjects, attendanceDays, scores.size(), averageScore(scores));
    }

    /**
     * 모의고사 평균 점수 (100점 만점으로 환산해서 평균, 반올림).
     * 예) 20점 만점에 15점(75점), 100점 만점에 80점 → (75 + 80) / 2 = 77.5 → 78점
     *
     * @return 제출한 응시가 없으면 null
     */
    private Long averageScore(List<SubmittedScore> scores) {
        OptionalDouble average = scores.stream()
                .filter(score -> score.getTotalPoints() > 0)
                .mapToDouble(score -> score.getScore() * 100.0 / score.getTotalPoints())
                .average();
        return average.isPresent() ? Long.valueOf(Math.round(average.getAsDouble())) : null;
    }
}
