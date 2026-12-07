package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.transfermath.dto.form.SignupRequest;
import com.transfermath.exception.BusinessException;
import com.transfermath.repository.UserRepository;

/**
 * 같은 가입 요청이 거의 동시에 두 번 들어오는 경우의 테스트. (가입 버튼을 두 번 누른 경우 등)
 * 두 가입이 실제로 동시에 실행되어야 하므로 @Transactional 을 쓰지 않는다.
 * 가입된 회원은 실제 DB 에 저장되므로, 끝나면 직접 지운다.
 */
@SpringBootTest
class UserServiceConcurrencyTest {

    private static final String LOGIN_ID = "junit_race02";

    @Autowired
    private UserService userService;
    @Autowired
    private UserRepository userRepository;

    @AfterEach
    void cleanUp() {
        userRepository.findByLoginId(LOGIN_ID).ifPresent(userRepository::delete);
    }

    @Test
    @DisplayName("같은 가입 요청이 동시에 두 번 오면 한 명만 가입되고, 나머지는 오류 화면 대신 '이미 사용 중' 안내가 된다")
    void signupTwiceAtTheSameTime() throws Exception {
        SignupRequest request = new SignupRequest();
        request.setLoginId(LOGIN_ID);
        request.setPassword("password1");
        request.setPasswordConfirm("password1");
        request.setName("테스트학생");
        request.setEmail(LOGIN_ID + "@test.com");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        int succeeded = 0;
        List<Throwable> failures = new ArrayList<>();
        try {
            List<Future<Long>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return userService.signup(request);
                }));
            }
            start.countDown(); // 두 가입을 함께 시작한다
            for (Future<Long> result : results) {
                try {
                    result.get(30, TimeUnit.SECONDS);
                    succeeded++;
                } catch (ExecutionException e) {
                    failures.add(e.getCause());
                }
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(succeeded).isEqualTo(1);
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0)).isInstanceOf(BusinessException.class)
                .hasMessageStartingWith("이미 사용 중인"); // 아이디 또는 이메일 (먼저 걸린 제약조건)
        assertThat(userRepository.findByLoginId(LOGIN_ID)).isPresent();
    }
}
