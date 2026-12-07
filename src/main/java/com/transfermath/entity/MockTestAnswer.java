package com.transfermath.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 모의고사 문항별 답안 Entity (MOCK_TEST_ANSWERS 테이블).
 *
 * "어느 응시에서 몇 번 문항에 무엇을 답했고, 맞았는지"를 저장한다.
 * 풀지 않은 문항도 한 행을 저장한다 (submittedAnswer = null, 오답 처리).
 * 직접 생성하지 않고 MockTestAttempt.addAnswer() 로만 만든다.
 *
 * 연관관계: MockTestAnswer(N) → MockTestAttempt(1), MockTestAnswer(N) → MockTestProblem(1)
 */
@Entity
@Table(name = "mock_test_answers", uniqueConstraints = {
        // 한 응시에서 같은 문항의 답은 하나만 (제출 버튼이 동시에 두 번 눌려도 두 번 채점되지 않게 막아 준다)
        @UniqueConstraint(name = "uk_mock_test_answers_item", columnNames = {"mock_test_attempt_id", "mock_test_problem_id"})
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자
public class MockTestAnswer extends BaseTimeEntity {

    // PK: Oracle 시퀀스 MOCK_TEST_ANSWERS_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "mock_test_answers_seq_generator")
    @SequenceGenerator(name = "mock_test_answers_seq_generator", sequenceName = "mock_test_answers_seq", allocationSize = 1)
    @Column(name = "mock_test_answer_id")
    private Long id;

    // 소속 응시 기록 (MOCK_TEST_ATTEMPTS.MOCK_TEST_ATTEMPT_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mock_test_attempt_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_mock_test_answers_attempt"))
    private MockTestAttempt attempt;

    // 문항 (MOCK_TEST_PROBLEMS.MOCK_TEST_PROBLEM_ID 를 참조하는 외래키). 문항 번호와 배점을 여기서 알 수 있다
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mock_test_problem_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_mock_test_answers_item"))
    private MockTestProblem mockTestProblem;

    // 제출한 답 (객관식: 보기 번호, 주관식: 입력한 답). 풀지 않았으면 null
    @Column(name = "submitted_answer", length = 200)
    private String submittedAnswer;

    // 정답 여부 (풀지 않은 문항은 false)
    @Column(name = "is_correct", nullable = false)
    private boolean correct;

    // MockTestAttempt.addAnswer() 에서만 호출한다 (같은 패키지에서만 사용 가능)
    MockTestAnswer(MockTestAttempt attempt, MockTestProblem mockTestProblem, String submittedAnswer, boolean correct) {
        this.attempt = attempt;
        this.mockTestProblem = mockTestProblem;
        this.submittedAnswer = submittedAnswer;
        this.correct = correct;
    }
}
