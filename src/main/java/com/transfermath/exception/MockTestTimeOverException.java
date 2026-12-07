package com.transfermath.exception;

import lombok.Getter;

/**
 * 제한 시간이 지난 뒤에 답안을 제출했을 때 발생하는 예외.
 */
@Getter
public class MockTestTimeOverException extends RuntimeException {

    // 안내 화면(모의고사 소개)으로 돌아가기 위한 모의고사 번호
    private final Long mockTestId;

    public MockTestTimeOverException(Long mockTestId) {
        super("제한 시간이 지나 답안이 제출되지 않았습니다. 다시 응시해 주세요.");
        this.mockTestId = mockTestId;
    }
}
