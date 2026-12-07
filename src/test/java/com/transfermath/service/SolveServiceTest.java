package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.entity.Problem;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;

/**
 * SolveService(답 제출, 채점, 풀이 기록 조회) 테스트.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class SolveServiceTest {

    @Autowired
    private SolveService solveService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    private User student;
    private User otherStudent;
    private Problem multipleChoice; // 객관식, 정답 "2"
    private Problem shortAnswer;    // 주관식, 정답 "1/3"

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_solve01"));
        otherStudent = userRepository.save(createUser("junit_solve02"));
        multipleChoice = problemRepository.save(Problem.builder()
                .title("junit 객관식").content("$\\int_0^1 x^2\\,dx$ 의 값은?")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("1/2").choice2("1/3").choice3("1/4").choice4("1").answer("2").build());
        shortAnswer = problemRepository.save(Problem.builder()
                .title("junit 주관식").content("$\\int_0^1 x^2\\,dx$ 의 값을 구하시오.")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("1/3").build());
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("테스트학생")
                .email(loginId + "@test.com").build();
    }

    @Test
    @DisplayName("정답을 제출하면 정답으로 채점되어 풀이 기록에 저장된다")
    void solveCorrect() {
        Long historyId = solveService.solve(student.getId(), multipleChoice.getId(), "2");

        SolveHistory history = solveService.findResult(historyId, student.getId());
        assertThat(history.isCorrect()).isTrue();
        assertThat(history.getSubmittedAnswer()).isEqualTo("2");
        assertThat(history.getProblem().getId()).isEqualTo(multipleChoice.getId());
    }

    @Test
    @DisplayName("오답을 제출하면 오답으로 저장되고, 제출한 답의 앞뒤 공백은 제거된다")
    void solveWrong() {
        Long historyId = solveService.solve(student.getId(), shortAnswer.getId(), "  1/2  ");

        SolveHistory history = solveService.findResult(historyId, student.getId());
        assertThat(history.isCorrect()).isFalse();
        assertThat(history.getSubmittedAnswer()).isEqualTo("1/2");
    }

    @Test
    @DisplayName("주관식은 중간 공백이 달라도 정답으로 채점된다")
    void solveShortAnswerWithSpaces() {
        Long historyId = solveService.solve(student.getId(), shortAnswer.getId(), "1 / 3");

        assertThat(solveService.findResult(historyId, student.getId()).isCorrect()).isTrue();
    }

    @Test
    @DisplayName("자동 채점: 값이 같은 다른 표기는 정답, 근삿값은 오답으로 저장된다")
    void solveWithEquivalentAnswer() {
        Long latexFraction = solveService.solve(student.getId(), shortAnswer.getId(), "$\\frac{1}{3}$");
        Long approximation = solveService.solve(student.getId(), shortAnswer.getId(), "0.333");

        assertThat(solveService.findResult(latexFraction, student.getId()).isCorrect()).isTrue();
        assertThat(solveService.findResult(approximation, student.getId()).isCorrect()).isFalse();
    }

    @Test
    @DisplayName("다른 회원의 풀이 기록이나 없는 기록은 조회할 수 없다")
    void findResultOfOtherUser() {
        Long historyId = solveService.solve(student.getId(), multipleChoice.getId(), "2");

        assertThatThrownBy(() -> solveService.findResult(historyId, otherStudent.getId()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> solveService.findResult(-1L, student.getId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("문제 목록용 최근 결과: 문제마다 가장 최근 풀이 결과만, 본인 기록만 반영된다")
    void findLastResults() {
        Problem notSolved = problemRepository.save(Problem.builder()
                .title("junit 안 푼 문제").content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("0").build());

        solveService.solve(student.getId(), multipleChoice.getId(), "1");    // 오답
        solveService.solve(student.getId(), multipleChoice.getId(), "2");    // 다시 풀어서 정답 (최근)
        solveService.solve(student.getId(), shortAnswer.getId(), "1/2");     // 오답
        solveService.solve(otherStudent.getId(), shortAnswer.getId(), "1/3"); // 다른 회원의 정답 (반영 안 됨)

        Map<Long, Boolean> results = solveService.findLastResults(student.getId(),
                List.of(multipleChoice, shortAnswer, notSolved));

        assertThat(results).containsEntry(multipleChoice.getId(), true);
        assertThat(results).containsEntry(shortAnswer.getId(), false);
        assertThat(results).doesNotContainKey(notSolved.getId());
        assertThat(solveService.findLastResults(student.getId(), List.of())).isEmpty();
    }

    @Test
    @DisplayName("한 문제의 풀이 기록을 최근 순으로 조회할 수 있다")
    void findHistories() {
        Long first = solveService.solve(student.getId(), multipleChoice.getId(), "1");
        Long second = solveService.solve(student.getId(), multipleChoice.getId(), "2");

        assertThat(solveService.findHistories(student.getId(), multipleChoice.getId()))
                .extracting(SolveHistory::getId)
                .containsExactly(second, first);
    }
}
