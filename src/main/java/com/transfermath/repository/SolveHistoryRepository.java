package com.transfermath.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.enums.MathSubject;

/**
 * SolveHistory Entity 저장/조회용 Repository.
 * 최근 순 정렬은 id 역순(OrderByIdDesc)을 사용한다. id는 시퀀스로 1씩 증가하므로 클수록 최근 기록이다.
 */
public interface SolveHistoryRepository extends JpaRepository<SolveHistory, Long> {

    // 회원의 전체 풀이 기록 (최근 순)
    List<SolveHistory> findByUserIdOrderByIdDesc(Long userId);

    // 회원이 특정 문제를 푼 기록 (최근 순)
    List<SolveHistory> findByUserIdAndProblemIdOrderByIdDesc(Long userId, Long problemId);

    // 회원이 여러 문제를 푼 기록 (오래된 순). 문제 목록에 "최근 풀이 결과"를 표시할 때 사용
    // ProblemIdIn : WHERE problem_id IN (?, ?, ...)
    List<SolveHistory> findByUserIdAndProblemIdInOrderByIdAsc(Long userId, Collection<Long> problemIds);

    // ===== 관리자 화면 =====

    // 회원의 풀이 수 / 정답 수
    long countByUserId(Long userId);

    long countByUserIdAndCorrectTrue(Long userId);

    // 회원의 최근 풀이 10개 (문제 제목을 보여주므로 문제를 함께 조회)
    @EntityGraph(attributePaths = "problem")
    List<SolveHistory> findTop10ByUserIdOrderByIdDesc(Long userId);

    // 지정한 시각 이후의 전체 풀이 수 / 정답 수 (대시보드의 "오늘 풀이")
    long countByCreatedAtGreaterThanEqual(LocalDateTime from);

    long countByCreatedAtGreaterThanEqualAndCorrectTrue(LocalDateTime from);

    // ===== 주간 리포트 =====

    // 기간 [from, to) 동안 회원이 푼 기록을 과목별로 묶어 풀이 수와 정답 수를 센다 (푼 과목만 한 줄씩)
    // 기록을 하나씩 불러오지 않고 DB 에서 집계하므로, 풀이 기록이 많아도 쿼리는 한 번이다
    @Query("""
            select h.problem.subject as subject,
                   count(h) as solveCount,
                   sum(case when h.correct = true then 1 else 0 end) as correctCount
            from SolveHistory h
            where h.user.id = :userId and h.createdAt >= :from and h.createdAt < :to
            group by h.problem.subject
            """)
    List<SubjectSolveCount> countSolvesBySubject(@Param("userId") Long userId,
                                                @Param("from") LocalDateTime from,
                                                @Param("to") LocalDateTime to);

    // countSolvesBySubject 의 결과 한 줄 (과목, 풀이 수, 정답 수)
    interface SubjectSolveCount {
        MathSubject getSubject();

        long getSolveCount();

        long getCorrectCount();
    }

    // ===== 회원 탈퇴 =====

    // 회원의 풀이 기록 전체 삭제
    void deleteByUserId(Long userId);
}
