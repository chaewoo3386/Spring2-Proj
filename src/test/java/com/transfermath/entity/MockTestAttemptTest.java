package com.transfermath.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;

/**
 * MockTestAttempt(응시 기록)의 점수 계산과 상태(진행 중/제출 완료/시간 초과) 테스트.
 * DB 를 사용하지 않는 단순 단위 테스트이다. (객체만 만들어서 메서드를 확인)
 */
class MockTestAttemptTest {

    private MockTest mockTest; // 제한 시간 60분, 3문항 (2점, 3점, 5점)

    @BeforeEach
    void setUp() {
        mockTest = MockTest.builder().title("junit 모의고사").timeLimitMinutes(60).build();
        mockTest.addProblem(createProblem(), 1, 2);
        mockTest.addProblem(createProblem(), 2, 3);
        mockTest.addProblem(createProblem(), 3, 5);
    }

    private Problem createProblem() {
        return Problem.builder()
                .title("junit 문제").content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1").build();
    }

    private MockTestAttempt startedMinutesAgo(long minutes) {
        return MockTestAttempt.builder()
                .mockTest(mockTest)
                .startedAt(LocalDateTime.now().minusMinutes(minutes))
                .build();
    }

    private MockTestProblem item(int index) {
        return mockTest.getProblems().get(index);
    }

    @Test
    @DisplayName("제출하면 맞힌 문항의 배점 합이 점수가 된다 (풀지 않은 문항은 0점)")
    void submitCalculatesScore() {
        MockTestAttempt attempt = startedMinutesAgo(10);
        attempt.addAnswer(item(0), "1", true);   // 2점 정답
        attempt.addAnswer(item(1), "7", false);  // 3점 오답
        attempt.addAnswer(item(2), null, false); // 5점 미응답

        LocalDateTime submittedAt = LocalDateTime.now();
        attempt.submit(submittedAt);

        assertThat(attempt.isSubmitted()).isTrue();
        assertThat(attempt.getSubmittedAt()).isEqualTo(submittedAt);
        assertThat(attempt.getScore()).isEqualTo(2);
        assertThat(attempt.getCorrectCount()).isEqualTo(1);
        assertThat(attempt.getAnswers()).hasSize(3);
    }

    @Test
    @DisplayName("종료 시각 = 시작 시각 + 제한 시간, 걸린 시간 = 제출 시각 - 시작 시각")
    void deadlineAndElapsed() {
        LocalDateTime startedAt = LocalDateTime.of(2026, 9, 1, 10, 0, 0);
        MockTestAttempt attempt = MockTestAttempt.builder().mockTest(mockTest).startedAt(startedAt).build();

        assertThat(attempt.getDeadline()).isEqualTo(LocalDateTime.of(2026, 9, 1, 11, 0, 0));
        assertThat(attempt.getElapsedSeconds()).isZero(); // 제출 전

        attempt.submit(LocalDateTime.of(2026, 9, 1, 10, 52, 10));
        assertThat(attempt.getElapsedSeconds()).isEqualTo(52 * 60 + 10);
    }

    @Test
    @DisplayName("제한 시간이 남아 있으면 진행 중이고, 남은 시간을 초 단위로 알 수 있다")
    void inProgress() {
        MockTestAttempt attempt = startedMinutesAgo(10); // 60분 중 10분 지남

        assertThat(attempt.isInProgress()).isTrue();
        assertThat(attempt.isExpired()).isFalse();
        assertThat(attempt.getRemainingSeconds()).isBetween(49 * 60L, 50 * 60L);
    }

    @Test
    @DisplayName("제한 시간이 지나도 여유 시간(1분) 안이면 아직 제출할 수 있다")
    void withinGracePeriod() {
        MockTestAttempt attempt = MockTestAttempt.builder()
                .mockTest(mockTest)
                .startedAt(LocalDateTime.now().minusMinutes(60).minusSeconds(30)) // 종료 30초 후
                .build();

        assertThat(attempt.isExpired()).isFalse();
        assertThat(attempt.isInProgress()).isTrue();
        assertThat(attempt.getRemainingSeconds()).isZero(); // 화면의 타이머는 0
    }

    @Test
    @DisplayName("제출하지 않고 제한 시간 + 여유 시간이 지나면 시간 초과")
    void expired() {
        MockTestAttempt attempt = startedMinutesAgo(62);

        assertThat(attempt.isExpired()).isTrue();
        assertThat(attempt.isInProgress()).isFalse();
    }

    @Test
    @DisplayName("제출한 응시는 시간이 지나도 시간 초과가 아니다")
    void submittedIsNotExpired() {
        MockTestAttempt attempt = startedMinutesAgo(120);
        attempt.submit(LocalDateTime.now().minusMinutes(70));

        assertThat(attempt.isSubmitted()).isTrue();
        assertThat(attempt.isExpired()).isFalse();
        assertThat(attempt.isInProgress()).isFalse();
    }
}
