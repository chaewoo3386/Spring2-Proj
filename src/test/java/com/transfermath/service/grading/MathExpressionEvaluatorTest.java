package com.transfermath.service.grading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 채점용 수식 계산기 단위 테스트 (Spring, DB 없이 실행).
 * 입력은 AnswerGrader.normalize() 를 거친 형태(공백 없음, 소문자)로 넣는다.
 */
class MathExpressionEvaluatorTest {

    private static final double DELTA = 1e-12;

    private double eval(String text) {
        Double value = MathExpressionEvaluator.evaluate(text);
        assertThat(value).as("계산 가능해야 하는 수식: " + text).isNotNull();
        return value;
    }

    @Test
    @DisplayName("숫자와 사칙연산")
    void arithmetic() {
        assertThat(eval("2")).isEqualTo(2.0);
        assertThat(eval("0.5")).isEqualTo(0.5);
        assertThat(eval(".5")).isEqualTo(0.5);
        assertThat(eval("1+2*3")).isEqualTo(7.0);     // 곱셈 먼저
        assertThat(eval("(1+2)*3")).isEqualTo(9.0);   // 괄호 먼저
        assertThat(eval("1/2")).isEqualTo(0.5);
        assertThat(eval("10-2-3")).isEqualTo(5.0);    // 왼쪽부터
        assertThat(eval("-3+1")).isEqualTo(-2.0);
    }

    @Test
    @DisplayName("거듭제곱: 오른쪽부터 계산하고, 부호보다 먼저 계산한다")
    void power() {
        assertThat(eval("2^3")).isEqualTo(8.0);
        assertThat(eval("2^3^2")).isEqualTo(512.0);   // 2^(3^2)
        assertThat(eval("-2^2")).isEqualTo(-4.0);     // -(2^2)
        assertThat(eval("2^-1")).isEqualTo(0.5);
        assertThat(eval("2^{10}")).isEqualTo(1024.0);
    }

    @Test
    @DisplayName("LaTeX 표기: \\frac, \\sqrt, \\pi, \\ln")
    void latex() {
        assertThat(eval("\\frac{1}{2}")).isEqualTo(0.5);
        assertThat(eval("\\frac{\\pi}{2}")).isCloseTo(Math.PI / 2, within(DELTA));
        assertThat(eval("\\sqrt{12}")).isCloseTo(Math.sqrt(12), within(DELTA));
        assertThat(eval("\\sqrt2")).isCloseTo(Math.sqrt(2), within(DELTA));
        assertThat(eval("\\ln2")).isCloseTo(Math.log(2), within(DELTA));
        assertThat(eval("\\ln{e}")).isCloseTo(1.0, within(DELTA));
        assertThat(eval("-\\frac{1}{3}")).isCloseTo(-1.0 / 3, within(DELTA));
    }

    @Test
    @DisplayName("일반 표기: sqrt(), ln(), pi, e")
    void plainFunctions() {
        assertThat(eval("sqrt(3)")).isCloseTo(Math.sqrt(3), within(DELTA));
        assertThat(eval("ln(4)")).isCloseTo(Math.log(4), within(DELTA));
        assertThat(eval("pi")).isCloseTo(Math.PI, within(DELTA));
        assertThat(eval("e^2")).isCloseTo(Math.E * Math.E, within(DELTA));
    }

    @Test
    @DisplayName("곱셈 기호 생략: 2\\pi, 2\\sqrt{3}, 3(1+2)")
    void implicitMultiplication() {
        assertThat(eval("2\\pi")).isCloseTo(2 * Math.PI, within(DELTA));
        assertThat(eval("2\\sqrt{3}")).isCloseTo(2 * Math.sqrt(3), within(DELTA));
        assertThat(eval("3(1+2)")).isEqualTo(9.0);
        assertThat(eval("\\frac{1}{2}\\pi")).isCloseTo(Math.PI / 2, within(DELTA));
        assertThat(eval("2\\pi^2")).isCloseTo(2 * Math.PI * Math.PI, within(DELTA)); // 2 * (π^2)
        assertThat(eval("-2\\pi")).isCloseTo(-2 * Math.PI, within(DELTA));
    }

    @Test
    @DisplayName("곱셈 기호를 생략한 곱은 나눗셈보다 먼저 계산한다: 1/2\\pi = 1/(2π)")
    void implicitMultiplicationBeforeDivision() {
        assertThat(eval("1/2\\pi")).isCloseTo(1 / (2 * Math.PI), within(DELTA));
        assertThat(eval("2\\pi/3")).isCloseTo(2 * Math.PI / 3, within(DELTA));
        assertThat(eval("1/2*\\pi")).isCloseTo(Math.PI / 2, within(DELTA)); // * 를 쓰면 왼쪽부터
        assertThat(eval("\\pi/2")).isCloseTo(Math.PI / 2, within(DELTA));
    }

    @ParameterizedTest(name = "\"{0}\" 은 계산할 수 없다 → null")
    @ValueSource(strings = {
            "",          // 빈 값
            "x+1",       // 변수
            "2x",        // 변수
            "1,2",       // 쉼표
            "x=1",       // 등호
            "1/0",       // 0으로 나누기 → 무한대
            "\\sqrt{-1}",// 음수의 제곱근 → NaN
            "((1)",      // 괄호가 닫히지 않음
            "1.2.3",     // 잘못된 숫자
            "\\infty",   // 지원하지 않는 기호
            "발산"        // 문장
    })
    void notComputable(String text) {
        assertThat(MathExpressionEvaluator.evaluate(text)).isNull();
    }
}
