package com.transfermath.service.admin;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.DashboardSummary;
import com.transfermath.entity.enums.ReportStatus;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemReportRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.AttendanceService;

import lombok.RequiredArgsConstructor;

/**
 * 관리자 대시보드 요약 숫자 조회.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminDashboardService {

    private final UserRepository userRepository;
    private final ProblemRepository problemRepository;
    private final MockTestRepository mockTestRepository;
    private final AttendanceRepository attendanceRepository;
    private final SolveHistoryRepository solveHistoryRepository;
    private final MockTestAttemptRepository attemptRepository;
    private final ProblemReportRepository reportRepository;
    private final AttendanceService attendanceService;

    public DashboardSummary getSummary() {
        // 출석 날짜는 출석체크와 같은 기준(한국 시간)의 오늘
        LocalDate today = attendanceService.today();
        // 풀이/제출 시각(created_at, submitted_at)은 서버 시각으로 저장되므로 서버 시각 기준 오늘 0시부터 센다
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();

        return DashboardSummary.builder()
                .studentCount(userRepository.countByRole(UserRole.STUDENT))
                .adminCount(userRepository.countByRole(UserRole.ADMIN))
                .problemCount(problemRepository.count())
                .mockTestCount(mockTestRepository.count())
                .todayAttendanceCount(attendanceRepository.countByAttendanceDateAndUserRole(today, UserRole.STUDENT))
                .todaySolveCount(solveHistoryRepository.countByCreatedAtGreaterThanEqual(todayStart))
                .todayCorrectCount(solveHistoryRepository.countByCreatedAtGreaterThanEqualAndCorrectTrue(todayStart))
                .todayMockTestSubmitCount(attemptRepository.countBySubmittedAtGreaterThanEqual(todayStart))
                .pendingReportCount(reportRepository.countByStatus(ReportStatus.PENDING))
                .build();
    }
}
