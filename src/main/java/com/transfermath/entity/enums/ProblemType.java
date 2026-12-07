package com.transfermath.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 문제 유형.
 * - MULTIPLE_CHOICE : 객관식 → 정답은 보기 번호 ("3")
 * - SHORT_ANSWER    : 주관식 → 정답은 답 그대로 ("1/2")
 *
 * 주의: 값을 추가하면 PROBLEMS.PROBLEM_TYPE 컬럼의 CHECK 제약조건을 SQL Developer에서 직접 수정해야 한다.
 */
@Getter
@RequiredArgsConstructor
public enum ProblemType {
    MULTIPLE_CHOICE("객관식"),
    SHORT_ANSWER("주관식");

    private final String label;
}
