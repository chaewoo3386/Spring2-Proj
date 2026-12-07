package com.transfermath.dto.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 문제풀이 화면에서 제출하는 답.
 * 객관식: 선택한 보기 번호 ("3"), 주관식: 입력한 답 ("1/2")
 */
@Getter
@Setter
@NoArgsConstructor
public class SolveRequest {

    @NotBlank(message = "답을 입력(선택)해 주세요.")
    @Size(max = 200, message = "답은 200자 이하로 입력해 주세요.")
    private String answer;
}
