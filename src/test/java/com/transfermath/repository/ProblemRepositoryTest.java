package com.transfermath.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import com.transfermath.entity.Problem;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;

/**
 * ProblemRepository 테스트.
 * 실제 Oracle DB를 사용하고, 테스트가 끝나면 자동으로 롤백된다. (UserRepositoryTest 설명 참고)
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ProblemRepositoryTest {

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private TestEntityManager em;

    // 테스트용 객관식 문제 생성
    private Problem createMultipleChoice(String title, MathSubject subject) {
        return Problem.builder()
                .title(title)
                .content("다음 정적분의 값을 구하시오. $\\int_0^1 x^2\\,dx$")
                .subject(subject)
                .difficulty(Difficulty.EASY)
                .type(ProblemType.MULTIPLE_CHOICE)
                .choice1("$\\frac{1}{2}$")
                .choice2("$\\frac{1}{3}$")
                .choice3("$\\frac{1}{4}$")
                .choice4("$1$")
                .answer("2")
                .explanation("$\\int_0^1 x^2\\,dx = \\left[\\frac{x^3}{3}\\right]_0^1 = \\frac{1}{3}$")
                .source("junit 테스트 문제")
                .build();
    }

    @Test
    @DisplayName("객관식 문제를 저장하고 DB에서 다시 조회할 수 있다 (LaTeX 수식 포함)")
    void saveMultipleChoice() {
        Problem saved = problemRepository.save(createMultipleChoice("junit 정적분 계산", MathSubject.CALCULUS));
        em.flush(); // INSERT SQL 실행
        em.clear(); // 1차 캐시를 비워서 아래 조회가 실제 DB에서 SELECT 하도록 함

        Problem found = problemRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getTitle()).isEqualTo("junit 정적분 계산");
        assertThat(found.getContent()).contains("$\\int_0^1 x^2\\,dx$");
        assertThat(found.getSubject()).isEqualTo(MathSubject.CALCULUS);
        assertThat(found.getDifficulty()).isEqualTo(Difficulty.EASY);
        assertThat(found.getType()).isEqualTo(ProblemType.MULTIPLE_CHOICE);
        assertThat(found.getChoices()).containsExactly("$\\frac{1}{2}$", "$\\frac{1}{3}$", "$\\frac{1}{4}$", "$1$");
        assertThat(found.getAnswer()).isEqualTo("2");
        assertThat(found.getCreatedAt()).isNotNull(); // BaseTimeEntity 동작 확인
    }

    @Test
    @DisplayName("주관식 문제는 보기 없이 저장되고, getChoices()는 빈 리스트를 반환한다")
    void saveShortAnswer() {
        Problem problem = Problem.builder()
                .title("junit 극한 계산")
                .content("$\\lim_{x \\to 0} \\frac{\\sin 2x}{x}$ 의 값을 구하시오.")
                .subject(MathSubject.CALCULUS)
                .difficulty(Difficulty.MEDIUM)
                .type(ProblemType.SHORT_ANSWER)
                .answer("2")
                .build();

        Problem saved = problemRepository.save(problem);
        em.flush();
        em.clear();

        Problem found = problemRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getType()).isEqualTo(ProblemType.SHORT_ANSWER);
        assertThat(found.getChoices()).isEmpty();
        assertThat(found.getExplanation()).isNull();
    }

    @Test
    @DisplayName("4000byte가 넘는 긴 해설도 저장할 수 있다 (CLOB)")
    void saveLongExplanation() {
        String longExplanation = "풀이".repeat(3000); // 한글 6000자 = 약 18000byte
        Problem problem = Problem.builder()
                .title("junit 긴 해설")
                .content("긴 해설 저장 테스트")
                .subject(MathSubject.ENGINEERING_MATH)
                .difficulty(Difficulty.HARD)
                .type(ProblemType.SHORT_ANSWER)
                .answer("0")
                .explanation(longExplanation)
                .build();

        Problem saved = problemRepository.save(problem);
        em.flush();
        em.clear();

        Problem found = problemRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getExplanation()).isEqualTo(longExplanation);
    }

    @Test
    @DisplayName("과목별로 문제를 조회할 수 있다")
    void findBySubject() {
        problemRepository.save(createMultipleChoice("junit 미적분 문제", MathSubject.CALCULUS));
        problemRepository.save(createMultipleChoice("junit 선형대수 문제", MathSubject.LINEAR_ALGEBRA));
        em.flush();
        em.clear();

        List<Problem> result = problemRepository.findBySubject(MathSubject.LINEAR_ALGEBRA);

        assertThat(result).extracting(Problem::getTitle)
                .contains("junit 선형대수 문제")
                .doesNotContain("junit 미적분 문제");
        assertThat(result).allMatch(p -> p.getSubject() == MathSubject.LINEAR_ALGEBRA);
    }
}
