package com.transfermath.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.AttendanceCalendar;
import com.transfermath.entity.Attendance;
import com.transfermath.entity.User;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * 출석체크 비즈니스 로직.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AttendanceService {

    // 출석 날짜는 한국 시간 기준으로 정한다.
    // 서버 컴퓨터의 시간대(예: 해외 서버는 UTC)를 그대로 쓰면 한국 시간 오전 9시에 날짜가 바뀌는 문제가 생긴다.
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;

    /** 오늘 날짜 (한국 시간) */
    public LocalDate today() {
        return LocalDate.now(KOREA);
    }

    /**
     * 오늘 출석 체크.
     * @return true: 출석 완료, false: 오늘 이미 출석했음
     */
    @Transactional
    public boolean checkIn(Long userId) {
        LocalDate today = today();
        if (attendanceRepository.existsByUserIdAndAttendanceDate(userId, today)) {
            return false;
        }

        User user = userRepository.findById(userId).orElseThrow();
        // saveAndFlush: 바로 INSERT 한다. 거의 동시에 두 번 요청되면 두 번째 요청은
        // 여기서 UNIQUE 제약(uk_attendances_user_date) 오류가 난다. (Controller 에서 처리)
        attendanceRepository.saveAndFlush(Attendance.builder().user(user).attendanceDate(today).build());
        return true;
    }

    public boolean hasCheckedInToday(Long userId) {
        return attendanceRepository.existsByUserIdAndAttendanceDate(userId, today());
    }

    /** 총 출석 일수 */
    public long countAll(Long userId) {
        return attendanceRepository.countByUserId(userId);
    }

    /** 현재 연속 출석 일수 */
    public int countStreak(Long userId) {
        Set<LocalDate> dates = new HashSet<>(attendanceRepository.findAttendanceDatesByUserId(userId));
        return countStreak(dates, today());
    }

    /**
     * 연속 출석 일수 계산. 오늘(또는 어제)부터 하루씩 거꾸로 가면서 출석한 날을 센다.
     *  - 오늘 출석했으면 오늘부터 센다.
     *  - 오늘 아직 출석하지 않았으면 어제부터 센다. (오늘 안에 출석하면 이어지므로 0으로 끊지 않는다)
     * 예) 오늘이 9/10, 출석: 9/7, 9/8, 9/9 → 3 (오늘 출석하면 4)
     *     오늘이 9/10, 출석: 9/7, 9/8       → 0 (어제 빠짐)
     */
    static int countStreak(Set<LocalDate> attendedDates, LocalDate today) {
        LocalDate day = attendedDates.contains(today) ? today : today.minusDays(1);
        int streak = 0;
        while (attendedDates.contains(day)) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    /**
     * 그날 출석 기록 (관리자 출석 현황용).
     * @return key: 회원 번호, value: 출석 기록 (출석하지 않은 회원은 Map 에 없음)
     */
    public Map<Long, Attendance> findByDate(LocalDate date) {
        Map<Long, Attendance> attendances = new HashMap<>();
        for (Attendance attendance : attendanceRepository.findByAttendanceDate(date)) {
            attendances.put(attendance.getUser().getId(), attendance);
        }
        return attendances;
    }

    /** 월별 출석 달력 */
    public AttendanceCalendar getCalendar(Long userId, YearMonth month) {
        Set<LocalDate> attendedDates = attendanceRepository
                .findByUserIdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                        userId, month.atDay(1), month.atEndOfMonth())
                .stream()
                .map(Attendance::getAttendanceDate)
                .collect(Collectors.toSet());

        return new AttendanceCalendar(month, attendedDates, today());
    }
}
