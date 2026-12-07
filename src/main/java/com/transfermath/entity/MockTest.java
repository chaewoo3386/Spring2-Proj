package com.transfermath.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 모의고사(시험지) Entity (MOCK_TESTS 테이블).
 *
 * 어떤 문제가 몇 번 문항으로, 몇 점짜리로 들어가는지는 MockTestProblem 에 저장한다.
 * 문항은 시험지의 일부이므로 addProblem() 으로 추가하고, 시험지만 저장(save)하면 문항도 함께 저장된다.
 *
 * 연관관계: MockTest(1) ↔ MockTestProblem(N) → Problem(1)
 */
@Entity
@Table(name = "mock_tests")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자 (외부에서 new MockTest() 사용 금지)
public class MockTest extends BaseTimeEntity {

    // PK: Oracle 시퀀스 MOCK_TESTS_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "mock_tests_seq_generator")
    @SequenceGenerator(name = "mock_tests_seq_generator", sequenceName = "mock_tests_seq", allocationSize = 1)
    @Column(name = "mock_test_id")
    private Long id;

    // 모의고사 제목 (예: "2026 편입수학 실전 모의고사 1회")
    @Column(nullable = false, length = 200)
    private String title;

    // 설명 (선택)
    @Column(length = 1000)
    private String description;

    // 제한 시간 (분)
    @Column(name = "time_limit_minutes", nullable = false)
    private int timeLimitMinutes;

    // 문항 목록 (문항 번호 순으로 정렬해서 가져온다)
    // mappedBy : 외래키(MOCK_TEST_ID)는 MockTestProblem.mockTest 쪽에서 관리한다 (이 필드는 조회용)
    // cascade = ALL : 시험지를 저장/삭제하면 문항도 함께 저장/삭제된다
    // orphanRemoval : 목록에서 뺀 문항은 DB에서도 삭제된다
    @OneToMany(mappedBy = "mockTest", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("problemNumber ASC")
    private List<MockTestProblem> problems = new ArrayList<>();

    @Builder
    public MockTest(String title, String description, int timeLimitMinutes) {
        this.title = title;
        this.description = description;
        this.timeLimitMinutes = timeLimitMinutes;
    }

    // 시험지에 문항 추가 (문항 번호, 배점 지정)
    public void addProblem(Problem problem, int problemNumber, int points) {
        problems.add(new MockTestProblem(this, problem, problemNumber, points));
    }

    // 총점 (모든 문항 배점의 합)
    public int getTotalPoints() {
        return problems.stream()
                .mapToInt(MockTestProblem::getPoints)
                .sum();
    }
}
