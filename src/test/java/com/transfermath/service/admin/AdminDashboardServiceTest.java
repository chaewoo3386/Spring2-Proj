package com.transfermath.service.admin;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.DashboardSummary;
import com.transfermath.entity.Attendance;
import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.AttendanceService;

/**
 * AdminDashboardService(관리자 대시보드) 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 *
 * DB 에 이미 다른 데이터가 있어도 결과가 같도록, 데이터를 추가하기 전과 후의 차이로 확인한다.
 */
@SpringBootTest
@Transactional
class AdminDashboardServiceTest {

    @Autowired
    private AdminDashboardService dashboardService;

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    @Autowired
    private AttendanceRepository attendanceRepository;

    private User saveUser(String loginId, UserRole role) {
        return userRepository.save(User.builder()
                .loginId(loginId).password("test-password").name("테스트회원")
                .email(loginId + "@test.com").role(role).build());
    }

    @Test
    @DisplayName("회원/문제 수와 오늘의 출석(학생만), 풀이 수, 정답 수를 센다")
    void summary() {
        DashboardSummary before = dashboardService.getSummary();

        User student1 = saveUser("junit_dash01", UserRole.STUDENT);
        User student2 = saveUser("junit_dash02", UserRole.STUDENT);
        User admin = saveUser("junit_dash03", UserRole.ADMIN);
        Problem problem = problemRepository.save(Problem.builder()
                .title("junit 대시보드 문제").content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build());

        attendanceRepository.save(Attendance.builder().user(student1).attendanceDate(attendanceService.today()).build());
        attendanceRepository.save(Attendance.builder().user(admin).attendanceDate(attendanceService.today()).build()); // 관리자 (세지 않음)
        attendanceRepository.save(Attendance.builder().user(student2)
                .attendanceDate(attendanceService.today().minusDays(1)).build());                                     // 어제 (세지 않음)

        solveHistoryRepository.save(SolveHistory.builder().user(student1).problem(problem).submittedAnswer("1").correct(true).build());
        solveHistoryRepository.save(SolveHistory.builder().user(student1).problem(problem).submittedAnswer("2").correct(false).build());
        solveHistoryRepository.save(SolveHistory.builder().user(student2).problem(problem).submittedAnswer("1").correct(true).build());

        DashboardSummary after = dashboardService.getSummary();

        assertThat(after.getStudentCount() - before.getStudentCount()).isEqualTo(2);
        assertThat(after.getAdminCount() - before.getAdminCount()).isEqualTo(1);
        assertThat(after.getProblemCount() - before.getProblemCount()).isEqualTo(1);
        assertThat(after.getTodayAttendanceCount() - before.getTodayAttendanceCount()).isEqualTo(1);
        assertThat(after.getTodaySolveCount() - before.getTodaySolveCount()).isEqualTo(3);
        assertThat(after.getTodayCorrectCount() - before.getTodayCorrectCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("출석률과 정답률은 반올림한 백분율이고, 0으로 나누지 않는다")
    void rates() {
        DashboardSummary summary = DashboardSummary.builder()
                .studentCount(3).todayAttendanceCount(2)
                .todaySolveCount(0).todayCorrectCount(0)
                .build();

        assertThat(summary.getTodayAttendanceRate()).isEqualTo(67); // 2 / 3
        assertThat(summary.getTodayAccuracy()).isZero();            // 풀이 0회

        assertThat(DashboardSummary.builder().build().getTodayAttendanceRate()).isZero(); // 학생 0명
    }
}
