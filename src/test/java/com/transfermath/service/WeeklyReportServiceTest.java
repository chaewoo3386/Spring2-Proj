package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.WeeklyReport;
import com.transfermath.dto.WeeklyReport.WeekStats;
import com.transfermath.entity.Attendance;
import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * 주간 리포트 계산 테스트 (실제 Oracle DB, 테스트가 끝나면 롤백).
 * 그 주(월~일)에 속한 풀이·출석·모의고사 기록만 세는지, 지난주와 비교하는지, 집계 쿼리 횟수가 정해져 있는지 확인한다.
 *
 * generate_statistics: 실행한 SQL 수를 세기 위해 Hibernate 통계를 켠다 (이 테스트에서만)
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Transactional
class WeeklyReportServiceTest {

    // 리포트를 볼 주: 2026-11-09(월) ~ 11-15(일), 지난주: 11-02(월) ~ 11-08(일)
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 9);

    @Autowired
    private WeeklyReportService weeklyReportService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private User otherStudent;
    private Problem calculus;
    private Problem linearAlgebra;

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_weekly01"));
        otherStudent = userRepository.save(createUser("junit_weekly02"));
        calculus = problemRepository.save(createProblem("junit 주간 미적분", MathSubject.CALCULUS));
        linearAlgebra = problemRepository.save(createProblem("junit 주간 선형대수", MathSubject.LINEAR_ALGEBRA));
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("주간학생")
                .email(loginId + "@test.com").build();
    }

    private Problem createProblem(String title, MathSubject subject) {
        return Problem.builder()
                .title(title).content("내용")
                .subject(subject).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build();
    }

    // 풀이 기록 저장. 푼 시각(created_at)은 자동으로 지금 시각이 들어가므로 SQL 로 원하는 시각으로 바꾼다
    private void solve(User user, Problem problem, boolean correct, LocalDateTime solvedAt) {
        SolveHistory history = solveHistoryRepository.saveAndFlush(SolveHistory.builder()
                .user(user).problem(problem).submittedAnswer(correct ? "1" : "2").correct(correct).build());
        em.createNativeQuery("update solve_histories set created_at = ?1 where solve_history_id = ?2")
                .setParameter(1, solvedAt)
                .setParameter(2, history.getId())
                .executeUpdate();
    }

    private void attend(User user, LocalDate date) {
        attendanceRepository.save(Attendance.builder().user(user).attendanceDate(date).build());
    }

    // 2문항 모의고사 (배점 first, second)
    private MockTest createMockTest(String title, int first, int second) {
        MockTest mockTest = MockTest.builder().title(title).timeLimitMinutes(60).build();
        mockTest.addProblem(calculus, 1, first);
        mockTest.addProblem(linearAlgebra, 2, second);
        return mockTestRepository.save(mockTest);
    }

    // 응시하고 submittedAt 에 제출. firstCorrect / secondCorrect: 문항별 정답 여부
    private void submit(User user, MockTest mockTest, boolean firstCorrect, boolean secondCorrect, LocalDateTime submittedAt) {
        MockTestAttempt attempt = MockTestAttempt.builder()
                .user(user).mockTest(mockTest).startedAt(submittedAt.minusMinutes(30)).build();
        attempt.addAnswer(mockTest.getProblems().get(0), "1", firstCorrect);
        attempt.addAnswer(mockTest.getProblems().get(1), "1", secondCorrect);
        attempt.submit(submittedAt);
        attemptRepository.save(attempt);
    }

    @Test
    @DisplayName("그 주(월요일 0시 ~ 일요일 끝)의 풀이만 과목별로 세고, 다른 주와 다른 회원의 풀이는 세지 않는다")
    void solveCounts() {
        solve(student, calculus, true, MONDAY.atStartOfDay());                         // 월요일 0시 (포함)
        solve(student, calculus, false, MONDAY.plusDays(2).atTime(15, 0));
        solve(student, linearAlgebra, true, MONDAY.plusDays(6).atTime(23, 59, 59));    // 일요일 23:59:59 (포함)
        solve(student, calculus, true, MONDAY.plusWeeks(1).atStartOfDay());           // 다음 월요일 0시 (다음 주)
        solve(student, calculus, true, MONDAY.minusDays(1).atTime(12, 0));            // 지난주 일요일
        solve(otherStudent, calculus, true, MONDAY.plusDays(1).atTime(9, 0));         // 다른 회원

        WeeklyReport report = weeklyReportService.getReport(student.getId(), MONDAY.plusDays(3));

        assertThat(report.getWeekStart()).isEqualTo(MONDAY);
        WeekStats week = report.getCurrent();
        assertThat(week.getSolveCount()).isEqualTo(3);
        assertThat(week.getCorrectCount()).isEqualTo(2);
        assertThat(week.getAccuracy()).isEqualTo(67);
        assertThat(week.subject(MathSubject.CALCULUS).getSolveCount()).isEqualTo(2);
        assertThat(week.subject(MathSubject.CALCULUS).getAccuracy()).isEqualTo(50);
        assertThat(week.subject(MathSubject.LINEAR_ALGEBRA).getAccuracy()).isEqualTo(100);
        assertThat(week.subject(MathSubject.ENGINEERING_MATH).getSolveCount()).isZero();

        // 지난주에는 일요일 풀이 1개
        assertThat(report.getPrevious().getSolveCount()).isEqualTo(1);
        assertThat(report.getSolveChange().getText()).isEqualTo("▲ 2회");
    }

    @Test
    @DisplayName("출석은 그 주 월요일 ~ 일요일의 출석 날짜만 센다")
    void attendanceDays() {
        attend(student, MONDAY);
        attend(student, MONDAY.plusDays(3));
        attend(student, MONDAY.plusDays(6));    // 일요일 (포함)
        attend(student, MONDAY.plusDays(7));    // 다음 월요일
        attend(student, MONDAY.minusDays(1));   // 지난주 일요일
        attend(otherStudent, MONDAY.plusDays(1));

        WeeklyReport report = weeklyReportService.getReport(student.getId(), MONDAY);

        assertThat(report.getCurrent().getAttendanceDays()).isEqualTo(3);
        assertThat(report.getPrevious().getAttendanceDays()).isEqualTo(1);
        assertThat(report.getAttendanceChange().getText()).isEqualTo("▲ 2일");
    }

    @Test
    @DisplayName("모의고사 평균은 총점이 달라도 100점 만점으로 바꿔 평균을 낸다 (제출하지 않은 응시는 세지 않음)")
    void mockTestAverage() {
        MockTest twenty = createMockTest("junit 주간 20점 모의고사", 15, 5);  // 총점 20점
        MockTest ten = createMockTest("junit 주간 10점 모의고사", 8, 2);      // 총점 10점

        submit(student, twenty, true, false, MONDAY.plusDays(1).atTime(10, 0));    // 15 / 20 → 75점
        submit(student, ten, true, false, MONDAY.plusDays(4).atTime(10, 0));       // 8 / 10 → 80점
        submit(student, twenty, false, true, MONDAY.minusDays(3).atTime(10, 0));   // 지난주: 5 / 20 → 25점
        submit(otherStudent, ten, true, true, MONDAY.plusDays(2).atTime(10, 0));   // 다른 회원
        // 그 주에 시작했지만 제출하지 않은 응시
        attemptRepository.save(MockTestAttempt.builder()
                .user(student).mockTest(ten).startedAt(MONDAY.plusDays(5).atTime(9, 0)).build());

        WeeklyReport report = weeklyReportService.getReport(student.getId(), MONDAY);

        assertThat(report.getCurrent().getMockTestCount()).isEqualTo(2);
        assertThat(report.getCurrent().getMockTestAverage()).isEqualTo(78); // (75 + 80) / 2 = 77.5 → 78
        assertThat(report.getPrevious().getMockTestCount()).isEqualTo(1);
        assertThat(report.getPrevious().getMockTestAverage()).isEqualTo(25);
        assertThat(report.getMockTestAverageChange().getText()).isEqualTo("▲ 53점");
    }

    @Test
    @DisplayName("학습 기록이 없는 회원은 모두 0이고 정답률·평균 점수는 없음")
    void noRecords() {
        WeeklyReport report = weeklyReportService.getReport(student.getId(), MONDAY);

        assertThat(report.getCurrent().getSolveCount()).isZero();
        assertThat(report.getCurrent().getAccuracy()).isNull();
        assertThat(report.getCurrent().getAttendanceDays()).isZero();
        assertThat(report.getCurrent().getMockTestCount()).isZero();
        assertThat(report.getCurrent().getMockTestAverage()).isNull();
        assertThat(report.getSubjects()).hasSize(MathSubject.values().length);
    }

    @Test
    @DisplayName("날짜를 주지 않으면 이번 주(한국 날짜 기준)이고, 이번 주에서는 다음 주로 갈 수 없다")
    void thisWeek() {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));

        WeeklyReport report = weeklyReportService.getReport(student.getId(), null);

        assertThat(report.getWeekStart()).isEqualTo(WeeklyReport.mondayOf(today));
        assertThat(report.getNextWeek()).isNull();
        assertThat(weeklyReportService.getReport(student.getId(), MONDAY).getNextWeek()).isEqualTo(MONDAY.plusWeeks(1));
    }

    @Test
    @DisplayName("기록이 많아도 리포트는 집계 쿼리 6번(한 주에 3번 × 그 주·지난주)으로 계산한다")
    void fixedQueryCount() {
        for (int day = 0; day < 7; day++) {
            solve(student, calculus, day % 2 == 0, MONDAY.plusDays(day).atTime(10, 0));
            solve(student, linearAlgebra, true, MONDAY.plusDays(day).atTime(11, 0));
            attend(student, MONDAY.plusDays(day));
        }
        MockTest mockTest = createMockTest("junit 주간 쿼리 모의고사", 5, 5);
        submit(student, mockTest, true, true, MONDAY.plusDays(1).atTime(10, 0));
        submit(student, mockTest, true, false, MONDAY.plusDays(2).atTime(10, 0));
        em.flush();

        Statistics statistics = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        WeeklyReport report = weeklyReportService.getReport(student.getId(), MONDAY);

        assertThat(report.getCurrent().getSolveCount()).isEqualTo(14);
        assertThat(report.getCurrent().getAttendanceDays()).isEqualTo(7);
        assertThat(report.getCurrent().getMockTestAverage()).isEqualTo(75); // (100 + 50) / 2
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(6);
    }
}
