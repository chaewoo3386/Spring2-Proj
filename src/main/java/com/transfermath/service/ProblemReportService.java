package com.transfermath.service;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.entity.Problem;
import com.transfermath.entity.ProblemReport;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.ReportStatus;
import com.transfermath.entity.enums.ReportType;
import com.transfermath.exception.BusinessException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.ProblemReportRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * 문제 오류 신고 비즈니스 로직.
 *  - 학생: 문제에 오류 신고, 내 신고 내역 (관리자 답변 확인)
 *  - 관리자: 신고 목록(상태별), 신고 처리 (처리 완료 / 반려 + 답변)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProblemReportService {

    // 관리자 목록 한 페이지에 보여줄 신고 수
    private static final int PAGE_SIZE = 10;

    // 페이지 번호 상한: 건너뛸 행 수(페이지 번호 × PAGE_SIZE)는 int 범위를 넘을 수 없다
    private static final int MAX_PAGE = Integer.MAX_VALUE / PAGE_SIZE;

    private final ProblemReportRepository reportRepository;
    private final ProblemRepository problemRepository;
    private final UserRepository userRepository;

    /**
     * 문제 오류 신고 (학생).
     * 같은 문제에 아직 처리되지 않은 신고가 있으면 다시 신고할 수 없다. (처리된 뒤에는 다시 신고할 수 있다)
     *
     * @return 저장된 신고 번호
     * @throws NotFoundException 문제가 없는 경우
     * @throws BusinessException 처리를 기다리는 신고가 이미 있는 경우
     */
    @Transactional
    public Long report(Long userId, Long problemId, ReportType type, String content) {
        Problem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new NotFoundException("문제", problemId));
        if (reportRepository.existsByUserIdAndProblemIdAndStatus(userId, problemId, ReportStatus.PENDING)) {
            throw new BusinessException("이 문제에 대해 처리를 기다리는 신고가 이미 있습니다. 처리 결과는 내 신고 내역에서 확인할 수 있습니다.");
        }
        User user = userRepository.findById(userId).orElseThrow();

        ProblemReport report = ProblemReport.builder()
                .user(user).problem(problem).type(type).content(content.trim())
                .build();
        return reportRepository.save(report).getId();
    }

    /** 내 신고 내역 (최근 순) */
    public List<ProblemReport> findMine(Long userId) {
        return reportRepository.findByUserIdOrderByIdDesc(userId);
    }

    /**
     * 관리자 신고 목록 (최근 순, 페이지 단위).
     * @param status 보여줄 상태 (null 이면 전체)
     * @param page   0부터 시작하는 페이지 번호
     */
    public Page<ProblemReport> findPage(ReportStatus status, int page) {
        PageRequest pageRequest = PageRequest.of(Math.min(Math.max(page, 0), MAX_PAGE), PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        return (status == null) ? reportRepository.findAll(pageRequest) : reportRepository.findByStatus(status, pageRequest);
    }

    /** 상태별 신고 수 (목록 탭) */
    public Map<ReportStatus, Long> countByStatus() {
        Map<ReportStatus, Long> counts = new EnumMap<>(ReportStatus.class);
        for (ReportStatus status : ReportStatus.values()) {
            counts.put(status, reportRepository.countByStatus(status));
        }
        return counts;
    }

    /** 처리를 기다리는 신고 수 (관리자 대시보드) */
    public long countPending() {
        return reportRepository.countByStatus(ReportStatus.PENDING);
    }

    /**
     * 신고 1건 (관리자).
     * @throws NotFoundException 없는 신고인 경우
     */
    public ProblemReport findById(Long id) {
        return reportRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("오류 신고", id));
    }

    /** 같은 문제에 들어온 다른 신고 (관리자 신고 상세) */
    public List<ProblemReport> findOthers(ProblemReport report) {
        return reportRepository.findByProblemIdAndIdNotOrderByIdDesc(report.getProblem().getId(), report.getId());
    }

    /**
     * 신고 처리 (관리자). 변경 감지로 UPDATE 된다.
     * 이미 처리한 신고도 다시 처리할 수 있다 (예: 반려했다가 다시 확인해 보니 오류가 맞는 경우).
     *
     * @param status 처리 완료 또는 반려
     * @param reply  학생에게 보여줄 답변. 반려할 때는 꼭 적어야 한다
     * @throws BusinessException 상태를 접수로 되돌리려 하거나, 반려 이유가 없는 경우
     */
    @Transactional
    public void process(Long id, ReportStatus status, String reply) {
        if (status == ReportStatus.PENDING) {
            throw new BusinessException("처리 완료 또는 반려를 골라 주세요.");
        }
        String replyToSave = (reply == null || reply.isBlank()) ? null : reply.trim();
        if (status == ReportStatus.REJECTED && replyToSave == null) {
            throw new BusinessException("반려할 때는 학생에게 보여줄 이유를 적어 주세요.");
        }
        findById(id).process(status, replyToSave, LocalDateTime.now());
    }
}
