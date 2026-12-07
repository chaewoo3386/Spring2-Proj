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
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 오답노트 Entity (WRONG_ANSWERS 테이블).
 *
 * 회원이 틀린 문제를 "회원 + 문제" 당 한 행으로 관리한다.
 * 같은 문제를 여러 번 틀리면 새 행을 만들지 않고 wrongCount 를 1 증가시킨다.
 * (학생이 제출한 답은 SOLVE_HISTORIES 에 있으므로 여기에는 저장하지 않는다)
 *
 * 처음 틀린 시각은 BaseTimeEntity 의 createdAt 을 사용한다.
 * 과목은 따로 저장하지 않고 틀린 문제의 과목(problem.subject)을 쓴다. 오답노트 목록은 이 과목으로 나뉜다.
 * 연관관계: WrongAnswer(N) → User(1), WrongAnswer(N) → Problem(1)
 */
@Entity
@Table(name = "wrong_answers", uniqueConstraints = {
        // 같은 회원이 같은 문제로 오답노트를 두 번 만들 수 없음
        @UniqueConstraint(name = "uk_wrong_answers_user_problem", columnNames = {"user_id", "problem_id"})
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자 (외부에서 new WrongAnswer() 사용 금지)
public class WrongAnswer extends BaseTimeEntity {

    // PK: Oracle 시퀀스 WRONG_ANSWERS_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "wrong_answers_seq_generator")
    @SequenceGenerator(name = "wrong_answers_seq_generator", sequenceName = "wrong_answers_seq", allocationSize = 1)
    @Column(name = "wrong_answer_id")
    private Long id;

    // 문제를 틀린 회원 (USERS.USER_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_wrong_answers_user"))
    private User user;

    // 틀린 문제 (PROBLEMS.PROBLEM_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_wrong_answers_problem"))
    private Problem problem;

    // 이 문제를 틀린 횟수
    @Column(name = "wrong_count", nullable = false)
    private int wrongCount;

    // 복습 완료 여부 (NUMBER(1) 컬럼에 1/0 으로 저장)
    @Column(name = "is_reviewed", nullable = false)
    private boolean reviewed;

    // 학생이 남기는 메모 (틀린 이유, 헷갈린 개념 등). 선택
    @Column(length = 1000)
    private String memo;

    // 처음 틀렸을 때 생성: 틀린 횟수 1, 복습 전 상태
    @Builder
    public WrongAnswer(User user, Problem problem) {
        this.user = user;
        this.problem = problem;
        this.wrongCount = 1;
        this.reviewed = false;
    }

    // 같은 문제를 또 틀렸을 때: 틀린 횟수 +1, 다시 복습해야 하므로 복습 완료 해제
    public void increaseWrongCount() {
        this.wrongCount++;
        this.reviewed = false;
    }

    // 복습 완료 표시
    public void markAsReviewed() {
        this.reviewed = true;
    }

    // 메모 수정
    public void updateMemo(String memo) {
        this.memo = memo;
    }
}
