package com.transfermath.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import com.transfermath.entity.Attendance;
import com.transfermath.entity.User;

/**
 * AttendanceRepository 테스트.
 * 실제 Oracle DB를 사용하고, 테스트가 끝나면 자동으로 롤백된다. (UserRepositoryTest 설명 참고)
 * 날짜는 LocalDate.now() 대신 고정된 날짜를 사용해서 언제 실행해도 결과가 같도록 한다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AttendanceRepositoryTest {

    private static final LocalDate SEP_1 = LocalDate.of(2026, 9, 1);
    private static final LocalDate SEP_15 = LocalDate.of(2026, 9, 15);
    private static final LocalDate SEP_30 = LocalDate.of(2026, 9, 30);

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private TestEntityManager em;

    private User student;
    private User otherStudent;

    // 각 테스트 전에 회원 2명을 저장해 둔다
    @BeforeEach
    void setUp() {
        student = em.persist(createUser("junit_attend01"));
        otherStudent = em.persist(createUser("junit_attend02"));
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId)
                .password("test-password")
                .name("테스트학생")
                .email(loginId + "@test.com")
                .build();
    }

    private Attendance createAttendance(User user, LocalDate date) {
        return Attendance.builder().user(user).attendanceDate(date).build();
    }

    @Test
    @DisplayName("출석을 저장하고 DB에서 다시 조회할 수 있다")
    void saveAndFind() {
        Attendance saved = attendanceRepository.save(createAttendance(student, SEP_1));
        em.flush(); // INSERT SQL 실행
        em.clear(); // 1차 캐시를 비워서 아래 조회가 실제 DB에서 SELECT 하도록 함

        Attendance found = attendanceRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getAttendanceDate()).isEqualTo(SEP_1);
        assertThat(found.getCreatedAt()).isNotNull(); // 출석 체크한 시각
        assertThat(found.getUser().getLoginId()).isEqualTo("junit_attend01");
    }

    @Test
    @DisplayName("같은 회원이 같은 날짜에 두 번 출석할 수 없다 (UNIQUE 제약조건)")
    void duplicateAttendanceOnSameDateFails() {
        attendanceRepository.saveAndFlush(createAttendance(student, SEP_1));

        assertThatThrownBy(() -> attendanceRepository.saveAndFlush(createAttendance(student, SEP_1)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("UK_ATTENDANCES_USER_DATE");
    }

    @Test
    @DisplayName("다른 날짜에는 출석할 수 있고, 다른 회원은 같은 날짜에 출석할 수 있다")
    void attendOnDifferentDateOrByOtherUser() {
        attendanceRepository.saveAndFlush(createAttendance(student, SEP_1));
        attendanceRepository.saveAndFlush(createAttendance(student, SEP_15));     // 같은 회원, 다른 날짜
        attendanceRepository.saveAndFlush(createAttendance(otherStudent, SEP_1)); // 다른 회원, 같은 날짜

        assertThat(attendanceRepository.countByUserId(student.getId())).isEqualTo(2);
        assertThat(attendanceRepository.countByUserId(otherStudent.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("해당 날짜에 이미 출석했는지 확인할 수 있다")
    void existsByUserIdAndAttendanceDate() {
        attendanceRepository.saveAndFlush(createAttendance(student, SEP_1));

        assertThat(attendanceRepository.existsByUserIdAndAttendanceDate(student.getId(), SEP_1)).isTrue();
        assertThat(attendanceRepository.existsByUserIdAndAttendanceDate(student.getId(), SEP_15)).isFalse();
        assertThat(attendanceRepository.existsByUserIdAndAttendanceDate(otherStudent.getId(), SEP_1)).isFalse();
    }

    @Test
    @DisplayName("월별 출석 기록을 날짜순으로 조회할 수 있다 (시작일과 종료일 포함)")
    void findByMonth() {
        attendanceRepository.save(createAttendance(student, LocalDate.of(2026, 8, 31)));  // 8월 (제외)
        attendanceRepository.save(createAttendance(student, SEP_30));
        attendanceRepository.save(createAttendance(student, SEP_1));
        attendanceRepository.save(createAttendance(student, SEP_15));
        attendanceRepository.save(createAttendance(student, LocalDate.of(2026, 10, 1)));  // 10월 (제외)
        attendanceRepository.save(createAttendance(otherStudent, SEP_15));                // 다른 회원 (제외)
        em.flush();
        em.clear();

        List<Attendance> september = attendanceRepository
                .findByUserIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(student.getId(), SEP_1, SEP_30);

        assertThat(september).extracting(Attendance::getAttendanceDate)
                .containsExactly(SEP_1, SEP_15, SEP_30);
    }
}
