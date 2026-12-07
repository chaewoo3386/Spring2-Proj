package com.transfermath.entity;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.ColumnDefault;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 모의고사 응시 기록 Entity (MOCK_TEST_ATTEMPTS 테이블).
 *
 * 학생이 "시험 시작"을 누르면 한 행이 생기고(시작 시각 저장), 제출하면 제출 시각과 점수가 채워진다.
 * 같은 모의고사를 여러 번 응시하면 여러 행이 생긴다.
 * 문항별로 제출한 답은 MockTestAnswer 에 저장한다. 제출 전에 입력 중인 답은 draftAnswers 에 자동 저장된다.
 * 시험 중 다른 탭·창·프로그램으로 이동하면 이탈 횟수(leaveCount)가 1씩 늘어난다. (제출 전에만)
 * 이탈 횟수가 MAX_LEAVE_COUNT(3회)가 되면 시험이 자동으로 제출된다.
 *
 * 응시 상태
 *  - 진행 중  : 제출 전이고 제한 시간이 남아 있음
 *  - 제출 완료: submittedAt, score 가 있음
 *  - 시간 초과: 제출하지 않은 채로 제한 시간(+ 여유 1분)이 지남 → 점수 없음
 *
 * 연관관계: MockTestAttempt(N) → User(1), MockTestAttempt(N) → MockTest(1),
 *          MockTestAttempt(1) ↔ MockTestAnswer(N)
 */
@Entity
@Table(name = "mock_test_attempts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자
public class MockTestAttempt extends BaseTimeEntity {

    // 제출 마감 여유 시간(초). 시간이 다 되어 자동 제출될 때 네트워크 지연을 고려해 조금 더 받아 준다
    public static final long SUBMIT_GRACE_SECONDS = 60;

    // 이탈 횟수 제한. 이 횟수가 되면 시험 화면이 그때까지 입력한 답으로 자동 제출한다
    // (자동 제출 요청이 오지 않은 채로 시험 화면을 다시 열면 서버가 제출 처리한다: MockTestController.attempt)
    public static final int MAX_LEAVE_COUNT = 3;

    // PK: Oracle 시퀀스 MOCK_TEST_ATTEMPTS_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "mock_test_attempts_seq_generator")
    @SequenceGenerator(name = "mock_test_attempts_seq_generator", sequenceName = "mock_test_attempts_seq", allocationSize = 1)
    @Column(name = "mock_test_attempt_id")
    private Long id;

    // 응시한 회원 (USERS.USER_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_mock_test_attempts_user"))
    private User user;

    // 응시한 모의고사 (MOCK_TESTS.MOCK_TEST_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mock_test_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_mock_test_attempts_mock_test"))
    private MockTest mockTest;

    // 시험 시작 시각 (제한 시간은 이 시각부터 계산한다)
    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    // 제출 시각 (제출 전에는 null)
    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    // 점수: 맞힌 문항 배점의 합 (제출 전에는 null)
    private Integer score;

    // 맞힌 문항 수 (제출 전에는 null)
    @Column(name = "correct_count")
    private Integer correctCount;

    // 시험 화면 이탈 횟수: 시험 중 다른 탭·창·프로그램으로 이동한 횟수 (기본 0)
    // 시험 화면 스크립트가 이탈을 감지할 때마다 MockTestAttemptRepository.increaseLeaveCount 로 DB 에서 1씩 늘린다
    // @ColumnDefault: 응시 기록이 이미 있는 테이블에 컬럼을 추가할 때(ddl-auto=update) 기존 행을 0으로 채운다
    // updatable = false: 제출할 때 응시 기록을 UPDATE 해도 이 컬럼은 건드리지 않는다
    //   (제출 직전에 다른 요청이 늘린 이탈 횟수를, 제출 요청이 먼저 읽어 둔 값으로 덮어쓰지 않게)
    @ColumnDefault("0")
    @Column(name = "leave_count", nullable = false, updatable = false)
    private int leaveCount;

    // 제출 전에 입력한 답 (시험 화면이 답을 고를 때마다 자동 저장). JSON {"문항ID":"답", ...}, 저장 전에는 null
    // 시험 화면을 다시 열면(새로고침, 이어서 풀기) 이 답을 채워서 보여준다. 제출할 때 채점하는 답은 제출 폼의 답이다
    // updatable = false: MockTestAttemptRepository.saveDraftAnswers(UPDATE 한 번)로만 바꾼다
    //   (제출할 때 응시 기록을 UPDATE 해도, 먼저 읽어 둔 값으로 덮어쓰지 않게)
    @Lob
    @Column(name = "draft_answers", updatable = false)
    private String draftAnswers;

    // 문항별 답안. 제출할 때 addAnswer() 로 추가하면 응시 기록과 함께 저장된다 (cascade)
    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MockTestAnswer> answers = new ArrayList<>();

    @Builder
    public MockTestAttempt(User user, MockTest mockTest, LocalDateTime startedAt) {
        this.user = user;
        this.mockTest = mockTest;
        this.startedAt = startedAt;
    }

    // 문항 하나의 채점 결과 추가 (submittedAnswer 는 풀지 않았으면 null)
    public void addAnswer(MockTestProblem mockTestProblem, String submittedAnswer, boolean correct) {
        answers.add(new MockTestAnswer(this, mockTestProblem, submittedAnswer, correct));
    }

    // 제출 처리: 모든 문항을 addAnswer() 로 채점한 뒤 호출한다. 점수와 맞힌 문항 수를 계산해서 저장
    public void submit(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
        this.correctCount = (int) answers.stream().filter(MockTestAnswer::isCorrect).count();
        this.score = answers.stream()
                .filter(MockTestAnswer::isCorrect)
                .mapToInt(answer -> answer.getMockTestProblem().getPoints())
                .sum();
    }

    // 종료 시각 = 시작 시각 + 제한 시간
    public LocalDateTime getDeadline() {
        return startedAt.plusMinutes(mockTest.getTimeLimitMinutes());
    }

    public boolean isSubmitted() {
        return submittedAt != null;
    }

    // 제출하지 않았고, 종료 시각 + 여유 시간이 지났으면 시간 초과
    public boolean isExpired() {
        return !isSubmitted() && LocalDateTime.now().isAfter(getDeadline().plusSeconds(SUBMIT_GRACE_SECONDS));
    }

    public boolean isInProgress() {
        return !isSubmitted() && !isExpired();
    }

    // 이탈 횟수가 제한(3회)에 닿았는지. 닿았으면 더 풀 수 없고 자동 제출된다
    public boolean isLeaveLimitReached() {
        return leaveCount >= MAX_LEAVE_COUNT;
    }

    // 남은 시간(초). 시험 화면의 타이머가 이 값부터 줄어든다
    public long getRemainingSeconds() {
        long seconds = Duration.between(LocalDateTime.now(), getDeadline()).getSeconds();
        return Math.max(seconds, 0);
    }

    // 시작부터 제출까지 걸린 시간(초). 제출 전에는 0
    public long getElapsedSeconds() {
        if (!isSubmitted()) {
            return 0;
        }
        return Duration.between(startedAt, submittedAt).getSeconds();
    }
}
