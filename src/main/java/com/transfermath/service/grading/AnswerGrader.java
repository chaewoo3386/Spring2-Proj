package com.transfermath.service.grading;

import org.springframework.stereotype.Component;

import com.transfermath.entity.Problem;
import com.transfermath.entity.enums.ProblemType;

/**
 * 자동 채점.
 *
 * [객관식] 보기 번호가 같으면 정답 (" 2 " 와 "2" 는 같은 답)
 *
 * [주관식] 아래 순서로 확인해서 하나라도 맞으면 정답
 *   1. 표기 정리 후 글자 비교
 *      $, 공백, LaTeX 띄어쓰기(\,), \left \right 를 지우고, \dfrac→\frac, π→\pi, \cdot·\times→* 로 맞추고,
 *      대소문자를 구분하지 않는다.  예) "$\dfrac{1}{2}$" = "\frac{1}{2}",  "2x+1" = "2X + 1"
 *   2. 값 비교 (둘 다 계산할 수 있는 수식일 때)
 *      예) "1/2" = "0.5" = "\frac{1}{2}" = "2/4",  "\frac{\pi}{2}" = "π/2",  "2\sqrt{3}" = "\sqrt{12}"
 *      근삿값은 인정하지 않는다.  예) "0.333" ≠ "1/3",  "3.14" ≠ "\pi"
 */
@Component
public class AnswerGrader {

    // 값 비교 시 허용하는 오차 비율 (컴퓨터 실수 계산의 아주 작은 오차만 허용, 근삿값은 오답)
    private static final double TOLERANCE = 1e-9;

    /**
     * 문제 유형에 맞게 채점한다.
     */
    public boolean isCorrect(Problem problem, String submittedAnswer) {
        if (submittedAnswer == null || submittedAnswer.isBlank()) {
            return false;
        }
        if (problem.getType() == ProblemType.MULTIPLE_CHOICE) {
            return isSameChoice(problem.getAnswer(), submittedAnswer);
        }
        return isEquivalent(problem.getAnswer(), submittedAnswer);
    }

    /**
     * 주관식 채점: 두 답이 같은 답인지 확인한다.
     */
    public boolean isEquivalent(String correctAnswer, String submittedAnswer) {
        String correct = normalize(correctAnswer);
        String submitted = normalize(submittedAnswer);

        // 1. 표기 정리 후 글자 비교
        if (correct.equals(submitted)) {
            return true;
        }

        // 2. 값 비교 (둘 중 하나라도 계산할 수 없으면 오답)
        Double correctValue = MathExpressionEvaluator.evaluate(correct);
        Double submittedValue = MathExpressionEvaluator.evaluate(submitted);
        if (correctValue == null || submittedValue == null) {
            return false;
        }
        return isAlmostEqual(correctValue, submittedValue);
    }

    /**
     * 비교하기 좋게 답의 표기를 정리한다.
     * 예) " $\dfrac{1}{2}$ " → "\frac{1}{2}",  "2 π" → "2\pi"
     */
    static String normalize(String answer) {
        String s = answer;
        s = s.replace("$", "");                                     // 수식 표시 기호 $...$
        s = s.replace("\\left", "").replace("\\right", "");         // \left( \right) → ( )
        s = s.replace("\\dfrac", "\\frac").replace("\\tfrac", "\\frac");
        s = s.replace("\\,", "").replace("\\;", "").replace("\\!", "").replace("\\ ", ""); // LaTeX 띄어쓰기
        s = s.replace("\\cdot", "*").replace("\\times", "*").replace("×", "*");
        s = s.replace("π", "\\pi").replace("√", "\\sqrt");
        s = s.replaceAll("\\s+", "");                               // 모든 공백 제거
        return s.toLowerCase();                                     // 대소문자 구분 안 함
    }

    // 객관식: 보기 번호 비교
    private boolean isSameChoice(String answer, String submittedAnswer) {
        String correct = answer.trim();
        String submitted = submittedAnswer.trim();
        try {
            return Integer.parseInt(correct) == Integer.parseInt(submitted); // "02" 와 "2" 도 같은 번호
        } catch (NumberFormatException e) {
            return correct.equals(submitted);
        }
    }

    // 두 실수가 (아주 작은 계산 오차를 빼고) 같은지
    private boolean isAlmostEqual(double a, double b) {
        double scale = Math.max(1.0, Math.max(Math.abs(a), Math.abs(b)));
        return Math.abs(a - b) <= TOLERANCE * scale;
    }
}
