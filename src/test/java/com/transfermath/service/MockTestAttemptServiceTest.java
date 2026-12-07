package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAnswer;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.MockTestProblem;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.exception.MockTestTimeOverException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.repository.WrongAnswerRepository;

import jakarta.persistence.EntityManager;

/**
 * MockTestAttemptService(모의고사 응시, 채점) 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class MockTestAttemptServiceTest {

    @Autowired
    private MockTestAttemptService attemptService;

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WrongAnswerRepository wrongAnswerRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private User otherStudent;
    private Problem choiceProblem; // 객관식, 정답 2번
    private Problem shortProblem;  // 주관식, 정답 1/2
    private Problem thirdProblem;  // 주관식, 정답 3
    private MockTest mockTest;     // 1번 객관식 2점, 2번 주관식 3점, 3번 주관식 5점 / 60분

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_mock_att01"));
        otherStudent = userRepository.save(createUser("junit_mock_att02"));

        choiceProblem = problemRepository.save(Problem.builder()
                .title("junit 객관식").content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("1").choice2("2").choice3("3").choice4("4").answer("2").build());
        shortProblem = problemRepository.save(createShortAnswer("junit 주관식1", "1/2"));
        thirdProblem = problemRepository.save(createShortAnswer("junit 주관식2", "3"));

        mockTest = MockTest.builder().title("junit 응시 모의고사").timeLimitMinutes(60).build();
        mockTest.addProblem(choiceProblem, 1, 2);
        mockTest.addProblem(shortProblem, 2, 3);
        mockTest.addProblem(thirdProblem, 3, 5);
        mockTestRepository.save(mockTest);
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("테스트학생")
                .email(loginId + "@test.com").build();
    }

    private Problem createShortAnswer(String title, String answer) {
        return Problem.builder()
                .title(title).content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer(answer).build();
    }

    // 문항 ID 로 답안 Map 을 만든다 (index: 0 = 1번 문항)
    private Map<Long, String> answers(String first, String second, String third) {
        Map<Long, String> answers = new HashMap<>();
        answers.put(mockTest.getProblems().get(0).getId(), first);
        answers.put(mockTest.getProblems().get(1).getId(), second);
        answers.put(mockTest.getProblems().get(2).getId(), third);
        return answers;
    }

    // 지정한 시각에 시작한 응시 기록을 만든다 (시간 초과 테스트용)
    private MockTestAttempt startedAt(LocalDateTime startedAt) {
        return attemptRepository.save(MockTestAttempt.builder()
                .user(student).mockTest(mockTest).startedAt(startedAt).build());
    }

    private MockTestAttempt reload(Long attemptId) {
        em.flush();
        em.clear();
        return attemptRepository.findById(attemptId).orElseThrow();
    }

    // ===== 시험 시작 =====

    @Test
    @DisplayName("시험을 시작하면 시작 시각이 저장된 응시 기록이 생긴다")
    void start() {
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        Long attemptId = attemptService.start(student.getId(), mockTest.getId());

        MockTestAttempt attempt = reload(attemptId);
        assertThat(attempt.getStartedAt()).isAfter(before);
        assertThat(attempt.isInProgress()).isTrue();
        assertThat(attempt.getScore()).isNull();
    }

    @Test
    @DisplayName("진행 중인 응시가 있으면 다시 시작해도 새로 만들지 않고 같은 응시로 이어서 푼다")
    void startAgainResumes() {
        Long first = attemptService.start(student.getId(), mockTest.getId());
        Long second = attemptService.start(student.getId(), mockTest.getId());

        assertThat(second).isEqualTo(first);
        assertThat(attemptService.findAttempts(student.getId(), mockTest.getId())).hasSize(1);
    }

    @Test
    @DisplayName("제출했거나 시간 초과된 응시만 있으면 새 응시를 시작한다")
    void startAfterSubmittedOrExpired() {
        Long submitted = attemptService.start(student.getId(), mockTest.getId());
        attemptService.submit(submitted, student.getId(), answers("2", "1/2", "3"));
        MockTestAttempt expired = startedAt(LocalDateTime.now().minusMinutes(90));

        Long newAttempt = attemptService.start(student.getId(), mockTest.getId());

        assertThat(newAttempt).isNotIn(submitted, expired.getId());
        assertThat(attemptService.findAttempts(student.getId(), mockTest.getId())).hasSize(3);
    }

    @Test
    @DisplayName("없는 모의고사는 시작할 수 없다")
    void startNotFound() {
        assertThatThrownBy(() -> attemptService.start(student.getId(), -1L))
                .isInstanceOf(NotFoundException.class);
    }

    // ===== 제출 / 채점 =====

    @Test
    @DisplayName("제출하면 문항별로 채점해서 점수를 계산한다 (주관식은 값이 같으면 정답, 풀지 않은 문항은 0점)")
    void submit() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());

        // 1번 정답(2점), 2번 0.5 = 1/2 정답(3점), 3번 미응답(5점)
        attemptService.submit(attemptId, student.getId(), answers(" 2 ", "0.5", "   "));

        MockTestAttempt attempt = reload(attemptId);
        assertThat(attempt.isSubmitted()).isTrue();
        assertThat(attempt.getScore()).isEqualTo(5);
        assertThat(attempt.getCorrectCount()).isEqualTo(2);

        Map<Long, MockTestAnswer> saved = attemptService.findAnswers(attempt);
        MockTestProblem[] items = mockTest.getProblems().toArray(new MockTestProblem[0]);
        assertThat(saved.get(items[0].getId()).getSubmittedAnswer()).isEqualTo("2"); // 앞뒤 공백 제거
        assertThat(saved.get(items[1].getId()).isCorrect()).isTrue();
        assertThat(saved.get(items[2].getId()).getSubmittedAnswer()).isNull();       // 빈 답 → 풀지 않음
        assertThat(saved.get(items[2].getId()).isCorrect()).isFalse();
    }

    @Test
    @DisplayName("답안 Map 에 없는 문항도 풀지 않은 문항으로 저장되고, 다른 모의고사의 문항 ID 는 무시한다")
    void submitWithMissingAndUnknownItems() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());
        Map<Long, String> answers = new HashMap<>();
        answers.put(mockTest.getProblems().get(0).getId(), "2");
        answers.put(-1L, "2"); // 이 모의고사에 없는 문항

        attemptService.submit(attemptId, student.getId(), answers);

        MockTestAttempt attempt = reload(attemptId);
        assertThat(attempt.getAnswers()).hasSize(3);
        assertThat(attempt.getScore()).isEqualTo(2);
    }

    @Test
    @DisplayName("틀린 문항과 풀지 않은 문항은 오답노트에 추가되고, 맞힌 문항은 추가되지 않는다")
    void submitRecordsWrongAnswers() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());

        attemptService.submit(attemptId, student.getId(), answers("2", "1/3", "")); // 정답, 오답, 미응답
        em.flush();
        em.clear();

        assertThat(wrongAnswerRepository.findByUserIdAndProblemId(student.getId(), choiceProblem.getId())).isEmpty();
        assertThat(wrongAnswerRepository.findByUserIdAndProblemId(student.getId(), shortProblem.getId())).isPresent();
        assertThat(wrongAnswerRepository.findByUserIdAndProblemId(student.getId(), thirdProblem.getId())).isPresent();
    }

    @Test
    @DisplayName("오답노트에 있던 문제를 모의고사에서 맞히면 복습 완료가 된다")
    void submitMarksReviewed() {
        wrongAnswerRepository.save(WrongAnswer.builder().user(student).problem(choiceProblem).build());
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());

        attemptService.submit(attemptId, student.getId(), answers("2", "", ""));
        em.flush();
        em.clear();

        WrongAnswer wrongAnswer = wrongAnswerRepository
                .findByUserIdAndProblemId(student.getId(), choiceProblem.getId()).orElseThrow();
        assertThat(wrongAnswer.isReviewed()).isTrue();
    }

    @Test
    @DisplayName("이미 제출한 응시는 다시 제출해도 채점 결과가 바뀌지 않는다")
    void submitTwice() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());
        attemptService.submit(attemptId, student.getId(), answers("2", "1/2", "3")); // 10점
        em.flush();
        em.clear();

        attemptService.submit(attemptId, student.getId(), answers("1", "", "")); // 다시 제출 (무시됨)

        MockTestAttempt attempt = reload(attemptId);
        assertThat(attempt.getScore()).isEqualTo(10);
        assertThat(attempt.getAnswers()).hasSize(3);
    }

    @Test
    @DisplayName("제한 시간 + 여유 시간이 지나면 제출할 수 없다 (채점하지 않음)")
    void submitAfterTimeOver() {
        MockTestAttempt attempt = startedAt(LocalDateTime.now().minusMinutes(62)); // 60분 시험

        assertThatThrownBy(() -> attemptService.submit(attempt.getId(), student.getId(), answers("2", "1/2", "3")))
                .isInstanceOf(MockTestTimeOverException.class)
                .extracting("mockTestId").isEqualTo(mockTest.getId());
        assertThat(reload(attempt.getId()).isSubmitted()).isFalse();
    }

    @Test
    @DisplayName("제한 시간이 막 끝났어도 여유 시간(1분) 안에 도착한 제출은 채점한다")
    void submitWithinGracePeriod() {
        MockTestAttempt attempt = startedAt(LocalDateTime.now().minusMinutes(60).minusSeconds(20));

        attemptService.submit(attempt.getId(), student.getId(), answers("2", "1/2", "3"));

        assertThat(reload(attempt.getId()).getScore()).isEqualTo(10);
    }

    @Test
    @DisplayName("다른 회원의 응시 기록은 조회하거나 제출할 수 없다")
    void otherUsersAttempt() {
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());

        assertThatThrownBy(() -> attemptService.findAttempt(attemptId, otherStudent.getId()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> attemptService.submit(attemptId, otherStudent.getId(), answers("2", "", "")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("동시에 두 번 제출되어 이미 답안이 저장된 경우, 두 번째 채점은 UNIQUE 제약 오류로 저장되지 않는다")
    void concurrentSubmitIsBlockedByUniqueConstraint() {
        // 첫 번째 요청이 답안을 저장했지만, 두 번째 요청은 아직 "제출 전"으로 읽은 상황을 만든다
        Long attemptId = attemptService.start(student.getId(), mockTest.getId());
        MockTestAttempt attempt = attemptRepository.findById(attemptId).orElseThrow();
        attempt.addAnswer(mockTest.getProblems().get(0), "2", true);
        em.flush();
        em.clear();

        assertThatThrownBy(() -> attemptService.submit(attemptId, student.getId(), answers("2", "1/2", "3")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ===== 최고 점수 =====

    @Test
    @DisplayName("모의고사별 최고 점수: 제출한 응시 중 가장 높은 점수 (진행 중/시간 초과는 제외)")
    void findBestScores() {
        Long first = attemptService.start(student.getId(), mockTest.getId());
        attemptService.submit(first, student.getId(), answers("2", "", ""));     // 2점
        Long second = attemptService.start(student.getId(), mockTest.getId());
        attemptService.submit(second, student.getId(), answers("2", "1/2", "")); // 5점
        Long third = attemptService.start(student.getId(), mockTest.getId());
        attemptService.submit(third, student.getId(), answers("", "", ""));      // 0점
        attemptService.start(student.getId(), mockTest.getId());                   // 진행 중

        Map<Long, Integer> bestScores = attemptService.findBestScores(student.getId());

        assertThat(bestScores).containsEntry(mockTest.getId(), 5);
        assertThat(attemptService.findBestScores(otherStudent.getId())).isEmpty();
    }
}
