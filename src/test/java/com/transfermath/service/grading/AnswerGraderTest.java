package com.transfermath.service.grading;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.transfermath.entity.Problem;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;

/**
 * 자동 채점(AnswerGrader) 단위 테스트 (Spring, DB 없이 실행).
 * 아래 표의 각 줄이 하나의 테스트로 실행된다. (정답 | 학생이 제출한 답)
 */
class AnswerGraderTest {

    private final AnswerGrader grader = new AnswerGrader();

    private Problem problem(ProblemType type, String answer) {
        return Problem.builder()
                .title("채점 테스트").content("내용")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY)
                .type(type).answer(answer)
                .build();
    }

    // ===== 주관식: 정답으로 인정 =====

    @ParameterizedTest(name = "정답 [{0}] / 제출 [{1}] → 정답")
    @CsvSource(delimiter = '|', value = {
            // 같은 표기, 공백/대소문자 차이
            "2              | 2",
            "1/3            | ' 1 / 3 '",
            "2 \\pi         | 2\\pi",
            "e^x            | E^X",
            "2x+1           | 2X + 1",          // 계산할 수 없는 식도 표기만 같으면 정답
            // $ 기호, \dfrac, \left \right, LaTeX 띄어쓰기
            "\\frac{1}{2}   | $\\dfrac{1}{2}$",
            "(1+\\sqrt{2})  | \\left(1+\\sqrt{2}\\right)",
            "2\\sqrt{3}     | 2\\,\\sqrt{3}",
            // 분수 = 소수 = LaTeX 분수 = 약분 전 분수
            "1/2            | 0.5",
            "1/2            | \\frac{1}{2}",
            "\\frac{1}{2}   | 2/4",
            "-\\frac{1}{3}  | -1/3",
            "3              | 6/2",
            // π, √, e, ln
            "\\frac{\\pi}{2} | π/2",
            "\\frac{\\pi}{2} | 0.5\\pi",
            "\\frac{\\pi}{4} | \\pi/4",
            "\\frac{1}{2\\pi} | 1/2\\pi",       // 손글씨 관례: 1/2π = 1/(2π)
            "\\frac{1}{2\\pi} | 1/(2π)",
            "2\\sqrt{3}     | \\sqrt{12}",
            "2\\sqrt{3}     | 2√3",
            "\\sqrt{2}/2    | 1/\\sqrt{2}",
            "e^2            | e*e",
            "\\ln 4         | 2\\ln 2",
            "2\\pi          | 2 \\times \\pi",
            "6              | 2 \\cdot 3"
    })
    void equivalentAnswers(String correct, String submitted) {
        assertThat(grader.isCorrect(problem(ProblemType.SHORT_ANSWER, correct), submitted)).isTrue();
    }

    // ===== 주관식: 오답 =====

    @ParameterizedTest(name = "정답 [{0}] / 제출 [{1}] → 오답")
    @CsvSource(delimiter = '|', value = {
            "2              | 3",
            "1/3            | 1/2",
            "1/3            | 0.333",           // 근삿값은 오답
            "1/3            | 0.3333333",
            "\\pi           | 3.14",            // 근삿값은 오답
            "\\sqrt{2}      | 1.414",
            "2x+1           | 1+2x",            // 변수가 있는 식은 표기가 같아야 정답 (값 비교 안 함)
            "1/2            | x",
            "발산            | 수렴"
    })
    void wrongAnswers(String correct, String submitted) {
        assertThat(grader.isCorrect(problem(ProblemType.SHORT_ANSWER, correct), submitted)).isFalse();
    }

    @Test
    @DisplayName("빈 답이나 null 은 오답이다")
    void blankAnswer() {
        Problem problem = problem(ProblemType.SHORT_ANSWER, "2");
        assertThat(grader.isCorrect(problem, null)).isFalse();
        assertThat(grader.isCorrect(problem, "")).isFalse();
        assertThat(grader.isCorrect(problem, "   ")).isFalse();
    }

    // ===== 객관식 =====

    @Test
    @DisplayName("객관식은 보기 번호가 같으면 정답이다")
    void multipleChoice() {
        Problem problem = problem(ProblemType.MULTIPLE_CHOICE, "2");
        assertThat(grader.isCorrect(problem, "2")).isTrue();
        assertThat(grader.isCorrect(problem, " 2 ")).isTrue();
        assertThat(grader.isCorrect(problem, "02")).isTrue();
        assertThat(grader.isCorrect(problem, "3")).isFalse();
        assertThat(grader.isCorrect(problem, "4/2")).isFalse(); // 객관식은 값 비교를 하지 않는다
    }

    // ===== 표기 정리 =====

    @Test
    @DisplayName("normalize: $, 공백, LaTeX 표기 차이를 정리한다")
    void normalize() {
        assertThat(AnswerGrader.normalize(" $\\dfrac{1}{2}$ ")).isEqualTo("\\frac{1}{2}");
        assertThat(AnswerGrader.normalize("2 π")).isEqualTo("2\\pi");
        assertThat(AnswerGrader.normalize("\\left( 1 \\right)")).isEqualTo("(1)");
        assertThat(AnswerGrader.normalize("2 \\times 3")).isEqualTo("2*3");
    }
}
