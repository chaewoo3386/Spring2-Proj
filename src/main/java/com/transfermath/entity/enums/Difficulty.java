package com.transfermath.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 문제 난이도 (상/중/하).
 *
 * 주의: 값을 추가하면 PROBLEMS.DIFFICULTY 컬럼의 CHECK 제약조건을 SQL Developer에서 직접 수정해야 한다.
 */
@Getter
@RequiredArgsConstructor
public enum Difficulty {
    EASY("하"),
    MEDIUM("중"),
    HARD("상");

    private final String label;
}
