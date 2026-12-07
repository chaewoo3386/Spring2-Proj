package com.transfermath.dto.form;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 오답노트 메모 수정 폼. (비워서 저장하면 메모가 지워진다)
 */
@Getter
@Setter
@NoArgsConstructor
public class WrongAnswerMemoForm {

    @Size(max = 1000, message = "메모는 1000자 이하로 입력해 주세요.")
    private String memo;
}
