package com.transfermath.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 문제 오류 신고의 종류.
 * DB에는 이름 그대로("ANSWER" 등) 저장되고, 화면에는 label(한글)을 보여준다.
 *
 * 주의: 값을 추가하면 PROBLEM_REPORTS.REPORT_TYPE 컬럼의 CHECK 제약조건을 SQL Developer에서 직접 수정해야 한다.
 * (ddl-auto=update 는 CHECK 제약조건을 고쳐주지 않음 → 안 하면 ORA-02290 발생)
 */
@Getter
@RequiredArgsConstructor
public enum ReportType {
    ANSWER("정답이 틀림"),
    PROBLEM("문제·보기 오류"),
    EXPLANATION("해설 오류"),
    DISPLAY("오타·수식 표시 오류"),
    OTHER("기타");

    private final String label;
}
