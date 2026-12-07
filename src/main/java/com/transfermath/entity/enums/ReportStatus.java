package com.transfermath.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 문제 오류 신고의 처리 상태.
 * 학생이 신고하면 접수(PENDING), 관리자가 확인한 뒤 처리 완료(RESOLVED) 또는 반려(REJECTED)로 바꾼다.
 *
 * 주의: 값을 추가하면 PROBLEM_REPORTS.REPORT_STATUS 컬럼의 CHECK 제약조건을 SQL Developer에서 직접 수정해야 한다.
 */
@Getter
@RequiredArgsConstructor
public enum ReportStatus {
    PENDING("접수"),
    RESOLVED("처리 완료"),
    REJECTED("반려");

    private final String label;
}
