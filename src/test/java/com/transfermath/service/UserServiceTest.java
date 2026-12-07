package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.form.SignupRequest;
import com.transfermath.entity.MockTest;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.exception.BusinessException;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.repository.WrongAnswerRepository;

import jakarta.persistence.EntityManager;

/**
 * UserService 회원가입 / 회원 탈퇴 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class UserServiceTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private SignupRequest createRequest(String loginId, String email) {
        SignupRequest request = new SignupRequest();
        request.setLoginId(loginId);
        request.setPassword("password123");
        request.setPasswordConfirm("password123");
        request.setName("테스트학생");
        request.setEmail(email);
        return request;
    }

    @Test
    @DisplayName("회원가입하면 비밀번호가 암호화되어 학생 권한으로 저장된다")
    void signup() {
        Long id = userService.signup(createRequest("junit_signup01", "junit_signup01@test.com"));

        User user = userRepository.findById(id).orElseThrow();
        assertThat(user.getLoginId()).isEqualTo("junit_signup01");
        assertThat(user.getName()).isEqualTo("테스트학생");
        assertThat(user.getRole()).isEqualTo(UserRole.STUDENT);
        // 원래 비밀번호가 그대로 저장되지 않고, BCrypt 해시($2a$...)로 저장된다
        assertThat(user.getPassword()).isNotEqualTo("password123").startsWith("$2a$");
        assertThat(passwordEncoder.matches("password123", user.getPassword())).isTrue();
        assertThat(passwordEncoder.matches("wrong-password1", user.getPassword())).isFalse();
    }

    @Test
    @DisplayName("이미 사용 중인 아이디로 가입하면 loginId 중복 예외가 발생한다")
    void duplicateLoginId() {
        userService.signup(createRequest("junit_signup01", "junit_signup01@test.com"));

        assertThatThrownBy(() -> userService.signup(createRequest("junit_signup01", "junit_other@test.com")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("이미 사용 중인 아이디입니다.")
                .extracting("field").isEqualTo("loginId");
    }

    @Test
    @DisplayName("이미 사용 중인 이메일로 가입하면 email 중복 예외가 발생한다")
    void duplicateEmail() {
        userService.signup(createRequest("junit_signup01", "junit_signup01@test.com"));

        assertThatThrownBy(() -> userService.signup(createRequest("junit_signup02", "junit_signup01@test.com")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("이미 사용 중인 이메일입니다.")
                .extracting("field").isEqualTo("email");
    }

    // ===== 회원 탈퇴 =====

    @Autowired
    private SolveService solveService;

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private MockTestAttemptService attemptService;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private SolveHistoryRepository solveHistoryRepository;

    @Autowired
    private WrongAnswerRepository wrongAnswerRepository;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private EntityManager em;

    // 회원의 학습 기록을 만든다: 풀이 2개(오답 1, 정답 1), 오답노트 1개, 출석 1일, 모의고사 응시 1회(답안 1개)
    // @return 모의고사 응시 기록 번호
    private Long createStudyRecords(Long userId, Problem problem, MockTest mockTest) {
        solveService.solve(userId, problem.getId(), "1"); // 오답 → 오답노트에 추가
        solveService.solve(userId, problem.getId(), "2"); // 정답
        attendanceService.checkIn(userId);

        Long attemptId = attemptService.start(userId, mockTest.getId());
        attemptService.submit(attemptId, userId, Map.of(mockTest.getProblems().get(0).getId(), "2"));
        return attemptId;
    }

    private Problem saveProblem() {
        return problemRepository.save(Problem.builder()
                .title("junit 탈퇴 테스트 문제").content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("1").choice2("2").choice3("3").choice4("4").answer("2").build());
    }

    private MockTest saveMockTest(Problem problem) {
        MockTest mockTest = MockTest.builder().title("junit 탈퇴 테스트 모의고사").timeLimitMinutes(60).build();
        mockTest.addProblem(problem, 1, 5);
        return mockTestRepository.save(mockTest);
    }

    private long countAnswers(Long attemptId) {
        return em.createQuery("select count(a) from MockTestAnswer a where a.attempt.id = :attemptId", Long.class)
                .setParameter("attemptId", attemptId)
                .getSingleResult();
    }

    @Test
    @DisplayName("회원 탈퇴하면 회원 정보와 학습 기록(풀이, 오답노트, 출석, 모의고사)이 모두 삭제되고, 다른 회원의 기록은 그대로다")
    void withdraw() {
        Problem problem = saveProblem();
        MockTest mockTest = saveMockTest(problem);
        Long userId = userService.signup(createRequest("junit_withdraw01", "junit_withdraw01@test.com"));
        Long otherId = userService.signup(createRequest("junit_withdraw02", "junit_withdraw02@test.com"));
        Long attemptId = createStudyRecords(userId, problem, mockTest);
        Long otherAttemptId = createStudyRecords(otherId, problem, mockTest);

        userService.withdraw(userId, "password123");
        em.flush(); // DELETE 를 DB 에 실행한다 (외래키가 남아 있으면 여기서 오류)
        em.clear();

        assertThat(userRepository.findById(userId)).isEmpty();
        assertThat(solveHistoryRepository.countByUserId(userId)).isZero();
        assertThat(wrongAnswerRepository.countByUserId(userId)).isZero();
        assertThat(attendanceRepository.countByUserId(userId)).isZero();
        assertThat(attemptRepository.findById(attemptId)).isEmpty();
        assertThat(countAnswers(attemptId)).isZero();

        assertThat(userRepository.findById(otherId)).isPresent();
        assertThat(solveHistoryRepository.countByUserId(otherId)).isEqualTo(2);
        assertThat(wrongAnswerRepository.countByUserId(otherId)).isEqualTo(1);
        assertThat(attendanceRepository.countByUserId(otherId)).isEqualTo(1);
        assertThat(attemptRepository.findById(otherAttemptId)).isPresent();
        assertThat(countAnswers(otherAttemptId)).isEqualTo(1);
    }

    @Test
    @DisplayName("탈퇴한 아이디와 이메일로 다시 가입할 수 있다")
    void signupAgainAfterWithdraw() {
        Long userId = userService.signup(createRequest("junit_withdraw01", "junit_withdraw01@test.com"));
        userService.withdraw(userId, "password123");
        em.flush();

        Long newId = userService.signup(createRequest("junit_withdraw01", "junit_withdraw01@test.com"));

        assertThat(newId).isNotEqualTo(userId);
    }

    @Test
    @DisplayName("비밀번호가 틀리면 탈퇴되지 않는다")
    void withdrawWithWrongPassword() {
        Long userId = userService.signup(createRequest("junit_withdraw01", "junit_withdraw01@test.com"));
        attendanceService.checkIn(userId);

        assertThatThrownBy(() -> userService.withdraw(userId, "wrong-password1"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("비밀번호가 맞지 않습니다.");
        assertThatThrownBy(() -> userService.withdraw(userId, ""))
                .isInstanceOf(BusinessException.class)
                .hasMessage("비밀번호가 맞지 않습니다.");

        assertThat(userRepository.findById(userId)).isPresent();
        assertThat(attendanceRepository.countByUserId(userId)).isEqualTo(1);
    }

    private User saveAdmin(String loginId) {
        return userRepository.save(User.builder()
                .loginId(loginId).password(passwordEncoder.encode("password123"))
                .name("테스트관리자").email(loginId + "@test.com").role(UserRole.ADMIN).build());
    }

    // 지정한 관리자만 남기고 나머지 관리자는 학생으로 바꾼다
    // (실제 DB 에 있는 관리자 수와 상관없이 시험하기 위해서이고, 테스트가 끝나면 롤백된다)
    private void leaveOnlyAdmins(User... admins) {
        List<User> keep = List.of(admins);
        userRepository.findByRoleOrderByNameAscIdAsc(UserRole.ADMIN).stream()
                .filter(admin -> !keep.contains(admin))
                .forEach(admin -> admin.changeRole(UserRole.STUDENT));
        userRepository.flush();
    }

    @Test
    @DisplayName("마지막 관리자는 비밀번호가 맞아도 탈퇴할 수 없다")
    void lastAdminCannotWithdraw() {
        User admin = saveAdmin("junit_withdraw_admin");
        leaveOnlyAdmins(admin);

        assertThatThrownBy(() -> userService.withdraw(admin.getId(), "password123"))
                .isInstanceOf(BusinessException.class)
                .hasMessageStartingWith("마지막 관리자는 탈퇴할 수 없습니다.");
        assertThat(userRepository.findById(admin.getId())).isPresent();
    }

    @Test
    @DisplayName("관리자가 2명이면 1명은 탈퇴할 수 있고, 남은 1명은 마지막 관리자라 탈퇴할 수 없다")
    void adminCanWithdrawWhenAnotherAdminExists() {
        User first = saveAdmin("junit_withdraw_admin");
        User second = saveAdmin("junit_withdraw_admin2");
        leaveOnlyAdmins(first, second);

        userService.withdraw(first.getId(), "password123");
        userRepository.flush();
        assertThat(userRepository.findById(first.getId())).isEmpty();

        assertThatThrownBy(() -> userService.withdraw(second.getId(), "password123"))
                .isInstanceOf(BusinessException.class)
                .hasMessageStartingWith("마지막 관리자는 탈퇴할 수 없습니다.");
        assertThat(userRepository.findById(second.getId())).isPresent();
    }

    @Test
    @DisplayName("다른 관리자가 있어도 비밀번호가 틀리면 관리자는 탈퇴되지 않는다")
    void adminWithdrawWithWrongPassword() {
        User first = saveAdmin("junit_withdraw_admin");
        saveAdmin("junit_withdraw_admin2");

        assertThatThrownBy(() -> userService.withdraw(first.getId(), "wrong-password1"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("비밀번호가 맞지 않습니다.");
        assertThat(userRepository.findById(first.getId())).isPresent();
    }
}
