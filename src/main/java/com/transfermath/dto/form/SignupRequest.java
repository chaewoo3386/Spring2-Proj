package com.transfermath.dto.form;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 회원가입 폼에서 입력받는 값.
 *
 * Controller 에서 @Valid 를 붙이면 아래 애너테이션 규칙으로 자동 검증되고,
 * 규칙에 맞지 않으면 message 가 화면의 해당 입력칸 아래에 표시된다.
 * (폼 값을 채워 넣기 위해 Setter 가 필요하다)
 */
@Getter
@Setter
@NoArgsConstructor
public class SignupRequest {

    // 아이디/비밀번호는 @NotBlank 대신 @NotNull 을 사용한다.
    // 빈 값("")은 @Pattern 에서도 걸리기 때문에, @NotBlank 를 같이 쓰면 오류 메시지가 2개 표시된다.
    @NotNull(message = "아이디를 입력해 주세요.")
    @Pattern(regexp = "^[a-zA-Z0-9_]{4,20}$", message = "아이디를 영문, 숫자, _ 만 사용해서 4~20자로 입력해 주세요.")
    private String loginId;

    // (?=.*[A-Za-z]) : 영문 1개 이상, (?=.*\d) : 숫자 1개 이상, \S{8,20} : 공백 없이 8~20자
    @NotNull(message = "비밀번호를 입력해 주세요.")
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)\\S{8,20}$", message = "비밀번호를 영문과 숫자를 포함해서 공백 없이 8~20자로 입력해 주세요.")
    private String password;

    @NotBlank(message = "비밀번호 확인을 입력해 주세요.")
    private String passwordConfirm;

    @NotBlank(message = "이름을 입력해 주세요.")
    @Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
    private String name;

    @NotBlank(message = "이메일을 입력해 주세요.")
    @Email(message = "이메일 형식이 올바르지 않습니다.")
    @Size(max = 100, message = "이메일은 100자 이하로 입력해 주세요.")
    private String email;
}
