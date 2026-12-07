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
 * 모의고사 문항 구성 Entity (MOCK_TEST_PROBLEMS 테이블).
 *
 * "어느 모의고사의 몇 번 문항이 어떤 문제이고, 배점이 몇 점인지"를 저장한다.
 * 직접 생성하지 않고 MockTest.addProblem() 으로만 만든다.
 *
 * 연관관계: MockTestProblem(N) → MockTest(1), MockTestProblem(N) → Problem(1)
 */
@Entity
@Table(name = "mock_test_problems", uniqueConstraints = {
        // 한 모의고사 안에서 문항 번호가 중복될 수 없음
        @UniqueConstraint(name = "uk_mock_test_problems_number", columnNames = {"mock_test_id", "problem_number"}),
        // 한 모의고사에 같은 문제를 두 번 넣을 수 없음
        @UniqueConstraint(name = "uk_mock_test_problems_problem", columnNames = {"mock_test_id", "problem_id"})
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자
public class MockTestProblem extends BaseTimeEntity {

    // PK: Oracle 시퀀스 MOCK_TEST_PROBLEMS_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "mock_test_problems_seq_generator")
    @SequenceGenerator(name = "mock_test_problems_seq_generator", sequenceName = "mock_test_problems_seq", allocationSize = 1)
    @Column(name = "mock_test_problem_id")
    private Long id;

    // 소속 모의고사 (MOCK_TESTS.MOCK_TEST_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mock_test_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_mock_test_problems_mock_test"))
    private MockTest mockTest;

    // 출제된 문제 (PROBLEMS.PROBLEM_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_mock_test_problems_problem"))
    private Problem problem;

    // 문항 번호 (1, 2, 3, ...)
    @Column(name = "problem_number", nullable = false)
    private int problemNumber;

    // 배점
    @Column(nullable = false)
    private int points;

    // MockTest.addProblem() 에서만 호출한다 (같은 패키지에서만 사용 가능)
    MockTestProblem(MockTest mockTest, Problem problem, int problemNumber, int points) {
        this.mockTest = mockTest;
        this.problem = problem;
        this.problemNumber = problemNumber;
        this.points = points;
    }
}
