package com.transfermath.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 편입수학 과목(영역).
 * DB에는 이름 그대로("CALCULUS" 등) 저장되고, 화면에는 label(한글)을 보여준다.
 *
 * 주의: 값을 추가하면 PROBLEMS.SUBJECT 컬럼의 CHECK 제약조건을 SQL Developer에서 직접 수정해야 한다.
 * (ddl-auto=update 는 CHECK 제약조건을 고쳐주지 않음 → 안 하면 ORA-02290 발생)
 */
@Getter
@RequiredArgsConstructor
public enum MathSubject {
    CALCULUS("미적분"),
    MULTIVARIABLE_CALCULUS("다변수 미적분"),
    LINEAR_ALGEBRA("선형대수"),
    ENGINEERING_MATH("공학수학");

    private final String label;
}
