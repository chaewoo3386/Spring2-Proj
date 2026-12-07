package com.transfermath.exception;

import lombok.Getter;

/**
 * 규칙에 맞지 않는 요청이라 처리할 수 없을 때 발생하는 예외.
 * 예) 아이디/이메일 중복, 비밀번호 불일치, 마지막 관리자 탈퇴, 사용 중인 문제·모의고사 삭제, 자기 권한 변경
 * 메시지는 화면에 그대로 보여 줄 문장으로 만든다. (Controller 가 catch 해서 오류 메시지로 표시한다)
 */
@Getter
public class BusinessException extends RuntimeException {

    // 문제가 된 입력칸 이름 (예: 회원가입의 "loginId", "email"). 입력칸과 관계없는 오류이면 null
    private final String field;

    public BusinessException(String message) {
        this(null, message);
    }

    public BusinessException(String field, String message) {
        super(message);
        this.field = field;
    }
}
