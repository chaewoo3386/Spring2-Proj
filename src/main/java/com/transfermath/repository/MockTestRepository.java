package com.transfermath.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.transfermath.entity.MockTest;

/**
 * MockTest Entity 저장/조회용 Repository.
 * 문항(MockTestProblem)은 MockTest 를 저장/삭제할 때 함께 처리되므로 별도 Repository를 만들지 않는다.
 */
public interface MockTestRepository extends JpaRepository<MockTest, Long> {

    // 모의고사 목록 (최신 순)
    // 목록에 문항 수와 총점을 보여주므로 문항 목록(problems)을 함께 조회한다 (모의고사마다 SELECT 가 추가로 나가지 않게)
    @EntityGraph(attributePaths = "problems")
    List<MockTest> findAllByOrderByIdDesc();

    // 시험지 + 문항 + 문제 내용을 쿼리 한 번으로 조회 (시험 화면, 결과 화면)
    // 이렇게 하지 않으면 30문항 시험지는 문항마다 문제를 조회해서 SELECT 가 30번 더 실행된다
    @EntityGraph(attributePaths = {"problems", "problems.problem"})
    Optional<MockTest> findWithProblemsById(Long id);
}
