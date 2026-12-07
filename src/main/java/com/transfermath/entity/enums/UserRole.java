package com.transfermath.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 회원 권한.
 * DB에는 이름 그대로("STUDENT", "ADMIN") 문자열로 저장되고, 화면에는 label(한글)을 보여준다.
 *
 * 주의: Hibernate가 USERS.ROLE 컬럼에 CHECK (role in ('STUDENT','ADMIN')) 제약조건을 만든다.
 * 나중에 권한을 추가하면 ddl-auto=update 는 이 제약조건을 고쳐주지 않으므로,
 * SQL Developer에서 CHECK 제약조건을 직접 수정해야 한다. (안 하면 ORA-02290 발생)
 */
@Getter
@RequiredArgsConstructor
public enum UserRole {
    STUDENT("학생"),
    ADMIN("관리자");

    private final String label;
}
