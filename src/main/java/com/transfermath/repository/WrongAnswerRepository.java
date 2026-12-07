package com.transfermath.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.transfermath.entity.WrongAnswer;

/**
 * WrongAnswer Entity 저장/조회용 Repository.
 * 최근 순 정렬은 id 역순(OrderByIdDesc)을 사용한다. id가 클수록 최근에 오답노트에 추가된 문제이다.
 */
public interface WrongAnswerRepository extends JpaRepository<WrongAnswer, Long> {

    // 회원 + 문제로 오답노트 조회 (이미 있으면 틀린 횟수 증가, 없으면 새로 생성할 때 사용)
    Optional<WrongAnswer> findByUserIdAndProblemId(Long userId, Long problemId);

    // 회원의 전체 오답노트 (최근 순)
    // @EntityGraph : 오답노트를 조회할 때 문제(problem)도 JOIN 해서 한 번에 가져온다.
    //   없으면 목록에서 문제 제목·과목을 꺼낼 때마다 PROBLEMS 를 한 번씩 더 조회한다 (N+1 문제)
    @EntityGraph(attributePaths = "problem")
    List<WrongAnswer> findByUserIdOrderByIdDesc(Long userId);

    // 회원의 오답노트 중 아직 복습하지 않은 문제만 (최근 순)
    @EntityGraph(attributePaths = "problem")
    List<WrongAnswer> findByUserIdAndReviewedFalseOrderByIdDesc(Long userId);

    // 목록 탭에 표시할 개수
    long countByUserId(Long userId);

    long countByUserIdAndReviewedFalse(Long userId);

    // 회원의 오답노트 전체 삭제 (회원 탈퇴)
    void deleteByUserId(Long userId);
}
