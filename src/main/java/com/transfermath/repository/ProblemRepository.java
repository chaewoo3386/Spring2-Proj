package com.transfermath.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.transfermath.entity.Problem;
import com.transfermath.entity.enums.MathSubject;

/**
 * Problem Entity 저장/조회용 Repository.
 * save, findById, findAll, delete 등 기본 메서드는 JpaRepository가 제공한다.
 */
public interface ProblemRepository extends JpaRepository<Problem, Long> {

    // 과목별 문제 목록 (전체)
    List<Problem> findBySubject(MathSubject subject);

    // 과목별 문제 목록 (페이지 단위). Pageable 에 페이지 번호/크기/정렬이 들어 있다
    Page<Problem> findBySubject(MathSubject subject, Pageable pageable);

    // ===== 해설 모음 =====

    // 회원이 한 번이라도 푼 문제 (페이지 단위)
    // exists : 그 문제의 풀이 기록이 하나라도 있으면 포함한다 (여러 번 풀어도 문제는 한 번만 나온다)
    @Query("select p from Problem p"
            + " where exists (select h.id from SolveHistory h where h.problem = p and h.user.id = :userId)")
    Page<Problem> findSolvedBy(@Param("userId") Long userId, Pageable pageable);

    // 회원이 한 번이라도 푼 문제 중 한 과목 (페이지 단위)
    @Query("select p from Problem p where p.subject = :subject"
            + " and exists (select h.id from SolveHistory h where h.problem = p and h.user.id = :userId)")
    Page<Problem> findSolvedBy(@Param("userId") Long userId, @Param("subject") MathSubject subject, Pageable pageable);
}
