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
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 문제 풀이 기록 Entity (SOLVE_HISTORIES 테이블).
 *
 * 학생이 문제를 한 번 풀 때마다 한 행씩 쌓인다. (같은 문제를 여러 번 풀면 여러 행)
 * 푼 시각은 BaseTimeEntity 의 createdAt 을 사용한다.
 *
 * 연관관계: SolveHistory(N) → User(1), SolveHistory(N) → Problem(1)
 */
@Entity
@Table(name = "solve_histories")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자 (외부에서 new SolveHistory() 사용 금지)
public class SolveHistory extends BaseTimeEntity {

    // PK: Oracle 시퀀스 SOLVE_HISTORIES_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "solve_histories_seq_generator")
    @SequenceGenerator(name = "solve_histories_seq_generator", sequenceName = "solve_histories_seq", allocationSize = 1)
    @Column(name = "solve_history_id")
    private Long id;

    // 문제를 푼 회원 (USERS.USER_ID 를 참조하는 외래키)
    // LAZY: 풀이 기록을 조회할 때 회원 정보는 실제로 사용하는 시점에 가져온다 (기본값 EAGER는 항상 함께 조회)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_solve_histories_user"))
    private User user;

    // 푼 문제 (PROBLEMS.PROBLEM_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_solve_histories_problem"))
    private Problem problem;

    // 학생이 제출한 답 (객관식: 보기 번호 "3", 주관식: 입력한 답)
    @Column(name = "submitted_answer", nullable = false, length = 200)
    private String submittedAnswer;

    // 정답 여부 (Oracle에는 boolean 타입이 없어서 NUMBER(1) 컬럼에 1/0 으로 저장된다)
    @Column(name = "is_correct", nullable = false)
    private boolean correct;

    @Builder
    public SolveHistory(User user, Problem problem, String submittedAnswer, boolean correct) {
        this.user = user;
        this.problem = problem;
        this.submittedAnswer = submittedAnswer;
        this.correct = correct;
    }
}
