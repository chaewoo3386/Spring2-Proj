package com.transfermath.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.transfermath.entity.MockTestAttempt;

/**
 * MockTestAttempt(모의고사 응시 기록) 저장/조회용 Repository.
 * 문항별 답안(MockTestAnswer)은 응시 기록을 저장할 때 함께 저장되므로 별도 Repository를 만들지 않는다.
 */
public interface MockTestAttemptRepository extends JpaRepository<MockTestAttempt, Long> {

    // 한 모의고사에 대한 내 응시 기록 (최근 순)
    List<MockTestAttempt> findByUserIdAndMockTestIdOrderByIdDesc(Long userId, Long mockTestId);

    // 내가 제출한 모든 응시 기록 (모의고사 목록의 "최고 점수" 계산용)
    List<MockTestAttempt> findByUserIdAndSubmittedAtIsNotNull(Long userId);

    // 모의고사의 응시 기록 수 (관리자 화면, 삭제 가능 여부 확인)
    long countByMockTestId(Long mockTestId);

    // ===== 관리자 화면 =====

    // 회원이 제출한 응시 기록 (최근 순). 모의고사 제목과 총점(문항 배점 합)을 보여주므로 함께 조회
    @EntityGraph(attributePaths = {"mockTest", "mockTest.problems"})
    List<MockTestAttempt> findByUserIdAndSubmittedAtIsNotNullOrderByIdDesc(Long userId);

    // 모의고사의 제출된 응시 결과 (점수 높은 순). 학생 이름을 보여주므로 회원을 함께 조회
    @EntityGraph(attributePaths = "user")
    List<MockTestAttempt> findByMockTestIdAndSubmittedAtIsNotNullOrderByScoreDescIdAsc(Long mockTestId);

    // 지정한 시각 이후 제출된 응시 수 (대시보드의 "오늘 모의고사 제출")
    long countBySubmittedAtGreaterThanEqual(LocalDateTime from);

    // ===== 시험 화면 이탈 기록 =====

    // 이탈 횟수 1 증가 (제출 전인 응시만). 반환값: 바뀐 행 수 (이미 제출했으면 0)
    // 조회한 값에 1을 더해 저장하면 거의 동시에 온 두 요청이 같은 값을 읽어 1번만 늘 수 있으므로,
    // UPDATE 한 번으로 DB 에서 바로 늘린다. 수정 시각(updated_at)도 함께 바꾼다
    // clearAutomatically: UPDATE 뒤에 영속성 컨텍스트를 비워서, 다음 조회가 DB 의 바뀐 값을 읽게 한다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update MockTestAttempt a
            set a.leaveCount = a.leaveCount + 1, a.updatedAt = local datetime
            where a.id = :id and a.submittedAt is null
            """)
    int increaseLeaveCount(@Param("id") Long attemptId);

    // 지금 이탈 횟수
    @Query("select a.leaveCount from MockTestAttempt a where a.id = :id")
    int findLeaveCountById(@Param("id") Long attemptId);

    // ===== 제출 전 답 자동 저장 =====

    // 입력 중인 답 저장 (제출 전인 응시만). 반환값: 바뀐 행 수 (이미 제출했으면 0)
    // 제출 처리와 거의 동시에 와도 제출된 응시는 바꾸지 않는다. 수정 시각(updated_at)도 함께 바꾼다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update MockTestAttempt a
            set a.draftAnswers = :draftAnswers, a.updatedAt = local datetime
            where a.id = :id and a.submittedAt is null
            """)
    int saveDraftAnswers(@Param("id") Long attemptId, @Param("draftAnswers") String draftAnswers);

    // ===== 주간 리포트 =====

    // 기간 [from, to) 에 회원이 제출한 응시의 점수와 그 모의고사의 총점 (응시마다 한 줄)
    // 모의고사마다 총점이 다르므로 100점 만점으로 바꿔 평균을 내기 위해 총점(문항 배점 합)을 함께 집계한다
    @Query("""
            select a.score as score, sum(p.points) as totalPoints
            from MockTestAttempt a join a.mockTest m join m.problems p
            where a.user.id = :userId and a.submittedAt >= :from and a.submittedAt < :to
            group by a.id, a.score
            """)
    List<SubmittedScore> findSubmittedScores(@Param("userId") Long userId,
                                             @Param("from") LocalDateTime from,
                                             @Param("to") LocalDateTime to);

    // findSubmittedScores 의 결과 한 줄 (점수, 총점)
    interface SubmittedScore {
        int getScore();

        long getTotalPoints();
    }

    // ===== 회원 탈퇴 =====

    // 회원의 응시 기록 전체 삭제. 응시 기록을 하나씩 조회해서 삭제하므로 문항별 답안(MockTestAnswer)도 cascade 로 함께 삭제된다
    void deleteByUserId(Long userId);
}
