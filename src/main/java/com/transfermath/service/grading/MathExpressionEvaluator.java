package com.transfermath.service.grading;

/**
 * 채점용 간단한 수식 계산기.
 * 정답과 학생 답이 "값이 같은지" 비교하기 위해, 답을 숫자로 계산한다.
 *
 * 지원하는 표기
 *   - 숫자: 정수, 소수 (2, -3, 0.5, .5)
 *   - 연산: + - * / ^ (거듭제곱), 괄호 ( ) { }
 *   - LaTeX: \frac{a}{b}, \sqrt{x}, \ln x, \pi
 *   - 일반 표기: sqrt(x), ln(x), pi, e (자연상수)
 *   - 곱셈 기호 생략: 2\pi, 2\sqrt{3}, 3(1+2)
 * 계산할 수 없는 답(변수가 있는 식, 문장, 0으로 나누기 등)은 null 을 돌려준다.
 *
 * 입력은 AnswerGrader.normalize() 로 정리된 문자열(공백 없음, 소문자)이라고 가정한다.
 *
 * [동작 방식: 재귀 하강 파서]
 * 연산자 우선순위가 낮은 것부터 메서드를 하나씩 만들고, 높은 우선순위는 아래 메서드에 맡긴다.
 *   parseExpression      : 덧셈, 뺄셈           (가장 낮은 우선순위)
 *   parseTerm            : 곱셈(*), 나눗셈(/)
 *   parseImplicitProduct : 곱셈 기호 생략 (2\pi)
 *   parseFactor          : 부호 (-2)
 *   parsePower           : 거듭제곱 (2^3)
 *   parsePrimary         : 숫자, 괄호, 상수(π, e), 함수(\sqrt, \ln), \frac  (가장 높은 우선순위)
 * 예) "1+2*3" → parseExpression 이 1 과 (2*3) 을 더한다. 2*3 은 parseTerm 이 먼저 계산한다.
 *
 * 곱셈 기호를 생략한 곱은 / 보다 먼저 계산한다: 1/2\pi = 1/(2π)
 * (손으로 "1/2π" 라고 쓰면 보통 1/(2π) 를 뜻하므로 학생의 의도에 맞춘다. \frac{1}{2}\pi 는 π/2)
 */
public final class MathExpressionEvaluator {

    private final String text; // 계산할 수식
    private int pos;           // 지금 읽고 있는 위치

    private MathExpressionEvaluator(String text) {
        this.text = text;
    }

    /**
     * 수식을 계산한다.
     * @return 계산 결과, 계산할 수 없으면 null
     */
    public static Double evaluate(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            MathExpressionEvaluator evaluator = new MathExpressionEvaluator(text);
            double value = evaluator.parseExpression();

            if (evaluator.pos != text.length()) {
                return null; // 계산하지 못한 글자가 남아 있음 (예: "1,2", "x=1")
            }
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return null; // 0으로 나누기, 음수의 제곱근 등
            }
            return value;
        } catch (IllegalArgumentException e) {
            return null; // 지원하지 않는 글자 (예: 변수 x)
        }
    }

    // 덧셈, 뺄셈: term (+|- term)*
    private double parseExpression() {
        double value = parseTerm();
        while (true) {
            if (eat('+')) {
                value += parseTerm();
            } else if (eat('-')) {
                value -= parseTerm();
            } else {
                return value;
            }
        }
    }

    // 곱셈, 나눗셈: implicitProduct (*|/ implicitProduct)*
    private double parseTerm() {
        double value = parseImplicitProduct();
        while (true) {
            if (eat('*')) {
                value *= parseImplicitProduct();
            } else if (eat('/')) {
                value /= parseImplicitProduct();
            } else {
                return value;
            }
        }
    }

    // 곱셈 기호 생략: 2\pi, 2\sqrt{3}, 3(1+2) 처럼 숫자 뒤에 괄호/상수/함수가 바로 오면 곱한다
    // 이 곱은 한 덩어리로 먼저 계산된다 → 1/2\pi = 1/(2π)
    private double parseImplicitProduct() {
        double value = parseFactor();
        while (startsImplicitMultiplication()) {
            value *= parsePower();
        }
        return value;
    }

    // 부호: -2, +2, --2
    private double parseFactor() {
        if (eat('+')) {
            return parseFactor();
        }
        if (eat('-')) {
            return -parseFactor(); // -2^2 = -(2^2) = -4 (수학의 일반적인 규칙)
        }
        return parsePower();
    }

    // 거듭제곱: primary (^ factor)?  → 2^3^2 = 2^(3^2), 2^-1 = 0.5
    private double parsePower() {
        double base = parsePrimary();
        if (eat('^')) {
            return Math.pow(base, parseFactor());
        }
        return base;
    }

    // 숫자, 괄호, 상수, 함수
    // 함수(\sqrt, \ln)는 바로 뒤의 숫자/괄호/상수 하나에만 적용된다 (\ln 2^2 = (\ln 2)^2)
    private double parsePrimary() {
        if (eat('(')) {
            double value = parseExpression();
            expect(')');
            return value;
        }
        if (eat('{')) {
            double value = parseExpression();
            expect('}');
            return value;
        }
        if (pos < text.length() && isNumberChar(text.charAt(pos))) {
            return parseNumber();
        }
        if (eatWord("\\frac")) {
            double numerator = parseBraced();
            double denominator = parseBraced();
            return numerator / denominator;
        }
        if (eatWord("\\sqrt") || eatWord("sqrt")) {
            return Math.sqrt(parsePrimary());
        }
        if (eatWord("\\ln") || eatWord("ln")) {
            return Math.log(parsePrimary());
        }
        if (eatWord("\\pi") || eatWord("pi")) {
            return Math.PI;
        }
        if (eat('e')) {
            return Math.E;
        }
        throw new IllegalArgumentException("계산할 수 없는 위치: " + pos);
    }

    // { 수식 } 형태 (\frac 의 분자/분모)
    private double parseBraced() {
        expect('{');
        double value = parseExpression();
        expect('}');
        return value;
    }

    // 숫자 읽기: 123, 0.5, .5
    private double parseNumber() {
        int start = pos;
        while (pos < text.length() && isNumberChar(text.charAt(pos))) {
            pos++;
        }
        return Double.parseDouble(text.substring(start, pos)); // "1.2.3" 처럼 잘못된 숫자는 NumberFormatException
    }

    // 곱셈 기호 생략이 가능한 위치인지: 다음 글자가 괄호, 상수, 함수로 시작하면 true
    private boolean startsImplicitMultiplication() {
        if (pos >= text.length()) {
            return false;
        }
        char c = text.charAt(pos);
        return c == '(' || c == '{' || c == '\\' || Character.isLetter(c);
    }

    private boolean isNumberChar(char c) {
        return Character.isDigit(c) || c == '.';
    }

    // 다음 글자가 c 이면 읽고 true
    private boolean eat(char c) {
        if (pos < text.length() && text.charAt(pos) == c) {
            pos++;
            return true;
        }
        return false;
    }

    // 다음 글자들이 word 이면 읽고 true
    private boolean eatWord(String word) {
        if (text.startsWith(word, pos)) {
            pos += word.length();
            return true;
        }
        return false;
    }

    // 다음 글자가 반드시 c 여야 한다 (괄호 닫기 등)
    private void expect(char c) {
        if (!eat(c)) {
            throw new IllegalArgumentException("'" + c + "' 가 필요한 위치: " + pos);
        }
    }
}
