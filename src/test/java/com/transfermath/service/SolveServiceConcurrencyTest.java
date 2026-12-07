package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.repository.WrongAnswerRepository;

/**
 * 같은 학생이 같은 문제를 거의 동시에 두 번 제출하는 경우의 테스트. (탭 두 개에서 함께 제출한 경우 등)
 * 두 채점이 실제로 동시에 실행되어야 하므로 @Transactional 을 쓰지 않는다.
 * 테스트 데이터는 실제 DB 에 저장되므로, 끝나면 직접 지운다.
 */
@SpringBootTest
class SolveServiceConcurrencyTest {

    @Autowired
    private SolveService solveService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ProblemRepository problemRepository;
    @Autowired
    private SolveHistoryRepository solveHistoryRepository;
    @Autowired
    private WrongAnswerRepository wrongAnswerRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private User student;
    private Problem problem; // 주관식, 정답 "2"

    @BeforeEach
    void setUp() {
        student = userRepository.save(User.builder()
                .loginId("junit_race01").password("test-password").name("테스트학생")
                .email("junit_race01@test.com").build());
        problem = problemRepository.save(Problem.builder()
                .title("junit 동시 제출").content("$1+1$ 의 값을 구하시오.")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("2").build());
    }

    @AfterEach
    void cleanUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            wrongAnswerRepository.deleteByUserId(student.getId());
            solveHistoryRepository.deleteByUserId(student.getId());
            problemRepository.deleteById(problem.getId());
            userRepository.deleteById(student.getId());
        });
    }

    @Test
    @DisplayName("같은 문제를 동시에 두 번 틀려도 오류 없이 두 번 모두 저장되고, 오답노트는 한 줄에 틀린 횟수 2회가 된다")
    void wrongTwiceAtTheSameTime() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Long>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return solveService.solve(student.getId(), problem.getId(), "3"); // 오답
                }));
            }
            start.countDown(); // 두 제출을 함께 시작한다
            for (Future<Long> result : results) {
                assertThat(result.get(30, TimeUnit.SECONDS)).isNotNull(); // 채점 중 예외가 나면 여기서 실패
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(solveHistoryRepository.countByUserId(student.getId())).isEqualTo(2);
        assertThat(wrongAnswerRepository.findByUserIdAndProblemId(student.getId(), problem.getId()))
                .get()
                .extracting(WrongAnswer::getWrongCount)
                .isEqualTo(2);
    }
}
