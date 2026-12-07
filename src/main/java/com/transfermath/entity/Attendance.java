package com.transfermath.entity;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 출석 Entity (ATTENDANCES 테이블).
 *
 * 학생이 출석 체크를 하면 "회원 + 날짜" 당 한 행이 생긴다. (행이 없는 날 = 출석하지 않은 날)
 * 출석 체크한 시각은 BaseTimeEntity 의 createdAt 을 사용한다.
 *
 * 연관관계: Attendance(N) → User(1)
 */
@Entity
@Table(name = "attendances", uniqueConstraints = {
        // 같은 회원이 같은 날짜에 두 번 출석할 수 없음
        @UniqueConstraint(name = "uk_attendances_user_date", columnNames = {"user_id", "attendance_date"})
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자 (외부에서 new Attendance() 사용 금지)
public class Attendance extends BaseTimeEntity {

    // PK: Oracle 시퀀스 ATTENDANCES_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "attendances_seq_generator")
    @SequenceGenerator(name = "attendances_seq_generator", sequenceName = "attendances_seq", allocationSize = 1)
    @Column(name = "attendance_id")
    private Long id;

    // 출석한 회원 (USERS.USER_ID 를 참조하는 외래키)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_attendances_user"))
    private User user;

    // 출석 날짜 (시각 없이 날짜만. Oracle DATE 컬럼)
    // created_at 은 시각까지 있어서 "하루 1번" 제약을 걸 수 없으므로 날짜 컬럼을 따로 둔다
    // (DATE 는 Oracle 예약어라 컬럼 이름으로 쓸 수 없음)
    // 주의: SQL Developer에서 직접 INSERT 할 때는 SYSDATE 대신 TRUNC(SYSDATE) 를 사용한다.
    //       Oracle DATE는 시각까지 저장하므로, 시각이 들어가면 "하루 1번" 제약과 날짜 조회가 맞지 않게 된다.
    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Builder
    public Attendance(User user, LocalDate attendanceDate) {
        this.user = user;
        this.attendanceDate = attendanceDate;
    }
}
