package com.transfermath.entity;

import java.time.LocalDateTime;

import com.transfermath.entity.enums.ReportStatus;
import com.transfermath.entity.enums.ReportType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * 문제 오류 신고 Entity (PROBLEM_REPORTS 테이블).
 *
 * 학생이 문제·정답·해설에서 잘못된 곳을 발견하면 신고하고, 관리자가 확인한 뒤 처리 완료/반려와 답변을 남긴다.
 * 신고한 시각은 BaseTimeEntity 의 createdAt 을 사용한다.
 * 연관관계: ProblemReport(N) → User(1), ProblemReport(N) → Problem(1)
 */
@Entity
@Table(name = "problem_reports")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자
public class ProblemReport extends BaseTimeEntity {

    // PK: Oracle 시퀀스 PROBLEM_REPORTS_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "problem_reports_seq_generator")
    @SequenceGenerator(name = "problem_reports_seq_generator", sequenceName = "problem_reports_seq", allocationSize = 1)
    @Column(name = "report_id")
    private Long id;

    // 신고한 회원 (USERS.USER_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_problem_reports_user"))
    private User user;

    // 신고한 문제 (PROBLEMS.PROBLEM_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_problem_reports_problem"))
    private Problem problem;

    // 신고 종류 (정답 오류, 해설 오류 등)
    @Enumerated(EnumType.STRING)
    @Column(name = "report_type", nullable = false, length = 20)
    private ReportType type;

    // 신고 내용 (어디가 어떻게 잘못됐는지)
    @Column(nullable = false, length = 1000)
    private String content;

    // 처리 상태: 접수 → 처리 완료 / 반려
    @Enumerated(EnumType.STRING)
    @Column(name = "report_status", nullable = false, length = 20)
    private ReportStatus status;

    // 관리자 답변 (처리 결과나 반려 이유). 학생의 내 신고 내역에 보인다
    @Column(name = "admin_reply", length = 500)
    private String adminReply;

    // 관리자가 처리한 시각 (접수 상태면 null)
    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    // 신고할 때 생성: 접수 상태
    @Builder
    public ProblemReport(User user, Problem problem, ReportType type, String content) {
        this.user = user;
        this.problem = problem;
        this.type = type;
        this.content = content;
        this.status = ReportStatus.PENDING;
    }

    // 관리자 처리 (처리 완료 또는 반려). 다시 처리하면 상태와 답변을 새 값으로 바꾼다
    public void process(ReportStatus status, String adminReply, LocalDateTime processedAt) {
        this.status = status;
        this.adminReply = adminReply;
        this.processedAt = processedAt;
    }

    public boolean isPending() {
        return status == ReportStatus.PENDING;
    }
}
