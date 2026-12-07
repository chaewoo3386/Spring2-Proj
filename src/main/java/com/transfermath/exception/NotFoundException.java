package com.transfermath.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * 찾는 데이터(문제, 모의고사, 회원, 풀이 기록, 오답노트, 응시 기록)가 없을 때 발생하는 예외.
 * 다른 회원의 기록을 보려고 할 때도 "없음"으로 응답해서 기록이 존재하는지조차 알 수 없게 한다.
 * @ResponseStatus(NOT_FOUND) : 이 예외가 Controller 밖으로 나가면 404 응답이 되고,
 * templates/error/404.html 화면이 표시된다.
 */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class NotFoundException extends RuntimeException {

    /**
     * @param name 찾던 대상 (예: "문제", "응시 기록")
     * @param id   찾던 번호
     */
    public NotFoundException(String name, Long id) {
        super(name + " " + id + "번을 찾을 수 없습니다.");
    }
}
