package com.transfermath.service.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.UserStudyStats;
import com.transfermath.entity.Attendance;
import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.exception.BusinessException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.repository.WrongAnswerRepository;

import jakarta.persistence.EntityManager;

/**
 * AdminUserService(관리자 회원 관리) 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class AdminUserServiceTest {

    @Autowired
    private AdminUserService adminUserService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    @Autowired
    private WrongAnswerRepository wrongAnswerRepository;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private User admin;
    private Problem problem1;
    private Problem problem2;

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_adm_svc01", "김철수", UserRole.STUDENT));
        admin = userRepository.save(createUser("junit_adm_svc02", "관리자", UserRole.ADMIN));
        problem1 = problemRepository.save(createProblem("junit 관리 통계 문제1"));
        problem2 = problemRepository.save(createProblem("junit 관리 통계 문제2"));
    }

    private User createUser(String loginId, String name, UserRole role) {
        return User.builder()
                .loginId(loginId).password("test-password").name(name)
                .email(loginId + "@test.com").role(role).build();
    }

    private Problem createProblem(String title) {
        return Problem.builder()
                .title(title).content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build();
    }

    private void solve(Problem problem, boolean correct) {
        solveHistoryRepository.save(SolveHistory.builder()
                .user(student).problem(problem).submittedAnswer("1").correct(correct).build());
    }

    // ===== 목록 / 검색 =====

    @Test
    @DisplayName("아이디 또는 이름으로 검색할 수 있다 (대소문자 구분 없음)")
    void search() {
        assertThat(adminUserService.findPage("JUNIT_ADM_SVC01", 0).getContent())
                .extracting(User::getLoginId).containsExactly("junit_adm_svc01");
        assertThat(adminUserService.findPage("철수", 0).getContent())
                .extracting(User::getLoginId).containsExactly("junit_adm_svc01");
        assertThat(adminUserService.findPage("junit_adm_svc", 0).getContent())
                .extracting(User::getLoginId).containsExactly("junit_adm_svc02", "junit_adm_svc01"); // 최근 가입 순
        assertThat(adminUserService.findPage("없는검색어xyz", 0).getContent()).isEmpty();
    }

    @Test
    @DisplayName("검색어가 없으면 전체 회원을 최근 가입 순으로 10명씩 보여준다")
    void findPageWithoutKeyword() {
        assertThat(adminUserService.findPage(null, 0).getContent())
                .hasSizeLessThanOrEqualTo(10)
                .first().extracting(User::getLoginId).isEqualTo("junit_adm_svc02");
        assertThat(adminUserService.findPage("  ", 0).getTotalElements())
                .isEqualTo(userRepository.count());
    }

    @Test
    @DisplayName("없는 회원은 조회할 수 없다")
    void notFound() {
        assertThatThrownBy(() -> adminUserService.findById(-1L))
                .isInstanceOf(NotFoundException.class);
    }

    // ===== 학습 현황 =====

    @Test
    @DisplayName("학습 현황: 풀이 수와 정답률, 오답노트 수, 출석 일수와 최근 출석일을 계산한다")
    void studyStats() {
        solve(problem1, false);
        solve(problem1, true);
        solve(problem2, true); // 3회 중 2회 정답 → 67%
        wrongAnswerRepository.save(WrongAnswer.builder().user(student).problem(problem1).build());
        WrongAnswer reviewed = wrongAnswerRepository.save(WrongAnswer.builder().user(student).problem(problem2).build());
        reviewed.markAsReviewed();
        attendanceRepository.save(Attendance.builder().user(student).attendanceDate(LocalDate.of(2026, 9, 1)).build());
        attendanceRepository.save(Attendance.builder().user(student).attendanceDate(LocalDate.of(2026, 9, 3)).build());
        em.flush();
        em.clear();

        UserStudyStats stats = adminUserService.getStudyStats(student.getId());

        assertThat(stats.getSolveCount()).isEqualTo(3);
        assertThat(stats.getCorrectCount()).isEqualTo(2);
        assertThat(stats.getAccuracy()).isEqualTo(67);
        assertThat(stats.getWrongAnswerCount()).isEqualTo(2);
        assertThat(stats.getNotReviewedCount()).isEqualTo(1);
        assertThat(stats.getAttendanceCount()).isEqualTo(2);
        assertThat(stats.getLastAttendanceDate()).isEqualTo(LocalDate.of(2026, 9, 3));
    }

    @Test
    @DisplayName("학습 기록이 없는 회원은 모두 0 이고, 최근 출석일은 없다")
    void emptyStudyStats() {
        UserStudyStats stats = adminUserService.getStudyStats(admin.getId());

        assertThat(stats.getSolveCount()).isZero();
        assertThat(stats.getAccuracy()).isZero(); // 0으로 나누지 않는다
        assertThat(stats.getLastAttendanceDate()).isNull();
    }

    @Test
    @DisplayName("최근 풀이는 10개까지 최근 순으로, 모의고사 기록은 제출한 것만 보여준다")
    void recentSolvesAndMockTests() {
        for (int i = 0; i < 12; i++) {
            solve(problem1, i % 2 == 0);
        }
        MockTest mockTest = MockTest.builder().title("junit 관리 모의고사").timeLimitMinutes(60).build();
        mockTest.addProblem(problem1, 1, 5);
        mockTestRepository.save(mockTest);
        MockTestAttempt submitted = MockTestAttempt.builder()
                .user(student).mockTest(mockTest).startedAt(LocalDateTime.now().minusMinutes(10)).build();
        submitted.addAnswer(mockTest.getProblems().get(0), "1", true);
        submitted.submit(LocalDateTime.now());
        attemptRepository.save(submitted);
        attemptRepository.save(MockTestAttempt.builder() // 진행 중 (제외)
                .user(student).mockTest(mockTest).startedAt(LocalDateTime.now()).build());
        em.flush();
        em.clear();

        assertThat(adminUserService.findRecentSolves(student.getId())).hasSize(10);
        assertThat(adminUserService.findMockTestAttempts(student.getId()))
                .singleElement()
                .satisfies(attempt -> {
                    assertThat(attempt.getScore()).isEqualTo(5);
                    assertThat(attempt.getMockTest().getTotalPoints()).isEqualTo(5);
                });
    }

    // ===== 권한 변경 =====

    @Test
    @DisplayName("다른 회원의 권한을 학생 ↔ 관리자로 바꿀 수 있다")
    void changeRole() {
        adminUserService.changeRole(student.getId(), UserRole.ADMIN, admin.getId());
        em.flush();
        em.clear();
        assertThat(userRepository.findById(student.getId()).orElseThrow().getRole()).isEqualTo(UserRole.ADMIN);

        adminUserService.changeRole(student.getId(), UserRole.STUDENT, admin.getId());
        em.flush();
        em.clear();
        assertThat(userRepository.findById(student.getId()).orElseThrow().getRole()).isEqualTo(UserRole.STUDENT);
    }

    @Test
    @DisplayName("자기 자신의 권한은 바꿀 수 없다")
    void cannotChangeOwnRole() {
        assertThatThrownBy(() -> adminUserService.changeRole(admin.getId(), UserRole.STUDENT, admin.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("자기 자신의 권한은 바꿀 수 없습니다.");
        assertThat(userRepository.findById(admin.getId()).orElseThrow().getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    @DisplayName("관리자 둘이 서로를 학생으로 바꾸려 해도 마지막 관리자의 권한은 바뀌지 않는다")
    void cannotChangeLastAdminRole() {
        // 요청을 보낸 관리자가 먼저 학생으로 바뀌어, admin 만 관리자로 남은 상황 (테스트가 끝나면 롤백된다)
        userRepository.findByRoleOrderByNameAscIdAsc(UserRole.ADMIN).stream()
                .filter(other -> !other.getId().equals(admin.getId()))
                .forEach(other -> other.changeRole(UserRole.STUDENT));
        em.flush();

        assertThatThrownBy(() -> adminUserService.changeRole(admin.getId(), UserRole.STUDENT, student.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("마지막 관리자의 권한은 바꿀 수 없습니다.");

        em.flush();
        em.clear();
        assertThat(userRepository.findById(admin.getId()).orElseThrow().getRole()).isEqualTo(UserRole.ADMIN);
    }
}
