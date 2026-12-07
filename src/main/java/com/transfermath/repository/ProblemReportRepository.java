package com.transfermath.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.transfermath.entity.ProblemReport;
import com.transfermath.entity.enums.ReportStatus;

/**
 * ProblemReport Entity 저장/조회용 Repository.
 * 목록에서 문제 제목과 신고한 회원을 함께 보여주므로 @EntityGraph 로 한 번에 JOIN 해서 가져온다 (N+1 방지).
 */
public interface ProblemReportRepository extends JpaRepository<ProblemReport, Long> {

    // 같은 회원이 같은 문제에 아직 처리되지 않은(접수) 신고를 이미 했는지 (중복 신고 방지)
    boolean existsByUserIdAndProblemIdAndStatus(Long userId, Long problemId, ReportStatus status);

    // 내 신고 내역 (최근 순)
    @EntityGraph(attributePaths = "problem")
    List<ProblemReport> findByUserIdOrderByIdDesc(Long userId);

    // 관리자 신고 목록: 상태별 / 전체 (정렬은 Pageable 로)
    @EntityGraph(attributePaths = {"problem", "user"})
    Page<ProblemReport> findByStatus(ReportStatus status, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"problem", "user"})
    Page<ProblemReport> findAll(Pageable pageable);

    // 상태별 신고 수 (관리자 대시보드, 목록 탭)
    long countByStatus(ReportStatus status);

    // 같은 문제에 들어온 다른 신고 (관리자 신고 상세)
    @EntityGraph(attributePaths = "user")
    List<ProblemReport> findByProblemIdAndIdNotOrderByIdDesc(Long problemId, Long id);

    // 회원 탈퇴 / 문제 삭제 시 그 신고도 함께 삭제
    void deleteByUserId(Long userId);

    void deleteByProblemId(Long problemId);
}
