package com.transfermath.dto.form;

import com.transfermath.entity.Problem;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 문제 등록/수정 폼에서 입력받는 값. (등록과 수정에서 같이 사용)
 *
 * 각 항목의 기본 규칙은 애너테이션으로 검증하고,
 * "객관식이면 보기 1~4 필수, 정답은 보기 번호" 같은 유형별 규칙은 ProblemAdminController 에서 검증한다.
 */
@Getter
@Setter
@NoArgsConstructor
public class ProblemForm {

    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 200, message = "제목은 200자 이하로 입력해 주세요.")
    private String title;

    @NotNull(message = "과목을 선택해 주세요.")
    private MathSubject subject;

    @NotNull(message = "난이도를 선택해 주세요.")
    private Difficulty difficulty;

    @NotNull(message = "문제 유형을 선택해 주세요.")
    private ProblemType type;

    @NotBlank(message = "문제 본문을 입력해 주세요.")
    private String content;

    // 객관식 보기 (주관식이면 저장하지 않음)
    @Size(max = 500, message = "보기는 500자 이하로 입력해 주세요.")
    private String choice1;

    @Size(max = 500, message = "보기는 500자 이하로 입력해 주세요.")
    private String choice2;

    @Size(max = 500, message = "보기는 500자 이하로 입력해 주세요.")
    private String choice3;

    @Size(max = 500, message = "보기는 500자 이하로 입력해 주세요.")
    private String choice4;

    @Size(max = 500, message = "보기는 500자 이하로 입력해 주세요.")
    private String choice5;

    @NotBlank(message = "정답을 입력해 주세요.")
    @Size(max = 200, message = "정답은 200자 이하로 입력해 주세요.")
    private String answer;

    // 해설 (선택)
    private String explanation;

    // 출처 (선택)
    @Size(max = 200, message = "출처는 200자 이하로 입력해 주세요.")
    private String source;

    // 수정 화면에서 기존 문제 내용을 폼에 채워 넣을 때 사용
    public static ProblemForm from(Problem problem) {
        ProblemForm form = new ProblemForm();
        form.setTitle(problem.getTitle());
        form.setSubject(problem.getSubject());
        form.setDifficulty(problem.getDifficulty());
        form.setType(problem.getType());
        form.setContent(problem.getContent());
        form.setChoice1(problem.getChoice1());
        form.setChoice2(problem.getChoice2());
        form.setChoice3(problem.getChoice3());
        form.setChoice4(problem.getChoice4());
        form.setChoice5(problem.getChoice5());
        form.setAnswer(problem.getAnswer());
        form.setExplanation(problem.getExplanation());
        form.setSource(problem.getSource());
        return form;
    }
}
