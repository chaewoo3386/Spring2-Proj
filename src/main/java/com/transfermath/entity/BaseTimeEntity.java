package com.transfermath.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;

/**
 * 생성 시각 / 수정 시각을 공통으로 관리하는 부모 클래스.
 *
 * 이 클래스를 상속(extends)한 Entity의 테이블에는 created_at, updated_at 컬럼이 자동으로 추가된다.
 * @MappedSuperclass : 이 클래스 자체의 테이블은 만들지 않고, 필드만 자식 Entity에 물려준다.
 */
@MappedSuperclass
@Getter
public abstract class BaseTimeEntity {

    // 생성 시각 (INSERT 시 자동 입력, 이후 변경 안 됨)
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // 수정 시각 (INSERT/UPDATE 시 자동 입력)
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
