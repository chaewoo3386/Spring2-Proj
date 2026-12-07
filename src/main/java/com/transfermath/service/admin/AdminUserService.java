package com.transfermath.service.admin;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.UserStudyStats;
import com.transfermath.dto.form.UserSearchCondition;
import com.transfermath.entity.Attendance;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.SolveHistory;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.exception.BusinessException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.repository.WrongAnswerRepository;
import com.transfermath.service.LoginService;

import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

/**
 * 관리자 회원 관리 비즈니스 로직. (회원 목록/검색, 학습 현황, 권한 변경)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminUserService {

    // 목록 한 페이지에 보여줄 회원 수
    private static final int PAGE_SIZE = 10;

    // 페이지 번호 상한: DB 에서 건너뛸 행 수(페이지 번호 × PAGE_SIZE)는 int 범위를 넘을 수 없다
    private static final int MAX_PAGE = Integer.MAX_VALUE / PAGE_SIZE;

    private final UserRepository userRepository;
    private final SolveHistoryRepository solveHistoryRepository;
    private final WrongAnswerRepository wrongAnswerRepository;
    private final AttendanceRepository attendanceRepository;
    private final MockTestAttemptRepository attemptRepository;
    private final LoginService loginService;

    /**
     * 회원 목록 (최근 가입 순, 페이지 단위).
     * @param keyword 아이디 또는 이름 검색어 (비어 있으면 전체)
     * @param page    0부터 시작하는 페이지 번호
     */
    public Page<User> findPage(String keyword, int page) {
        PageRequest pageRequest = PageRequest.of(Math.min(Math.max(page, 0), MAX_PAGE), PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        if (keyword == null || keyword.isBlank()) {
            return userRepository.findAll(pageRequest);
        }
        String trimmed = keyword.trim();
        return userRepository.findByLoginIdContainingIgnoreCaseOrNameContainingIgnoreCase(trimmed, trimmed, pageRequest);
    }

    /**
     * 회원 검색 (관리자 회원 목록). 검색어(아이디·이름·이메일), 권한, 접속 상태로 거르고 고른 순서로 정렬한다.
     * @param page 0부터 시작하는 페이지 번호 (음수면 첫 페이지, 너무 크면 상한으로)
     */
    public Page<User> search(UserSearchCondition condition, int page) {
        int size = condition.getPageSize();
        int maxPage = Integer.MAX_VALUE / size; // 건너뛸 행 수(페이지 번호 × 개수)가 int 범위를 넘지 않게
        PageRequest pageRequest = PageRequest.of(Math.min(Math.max(page, 0), maxPage), size); // 정렬은 searchSpec 에서
        return userRepository.findAll(searchSpec(condition), pageRequest);
    }

    /**
     * 검색 조건에 맞는 회원 전체를 CSV(엑셀에서 열 수 있는 쉼표 구분 파일) 내용으로 만든다.
     * 맨 앞의 BOM(﻿)은 엑셀이 한글을 UTF-8 로 읽게 하는 표시이다.
     */
    public String exportCsv(UserSearchCondition condition) {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        StringBuilder csv = new StringBuilder("﻿");
        csv.append("번호,아이디,이름,이메일,권한,가입일,마지막 접속\r\n");
        for (User user : userRepository.findAll(searchSpec(condition))) {
            csv.append(user.getId()).append(',')
                    .append(csvCell(user.getLoginId())).append(',')
                    .append(csvCell(user.getName())).append(',')
                    .append(csvCell(user.getEmail())).append(',')
                    .append(user.getRole().getLabel()).append(',')
                    .append(user.getCreatedAt().format(format)).append(',')
                    .append(user.getLastLoginAt() == null ? "" : user.getLastLoginAt().format(format))
                    .append("\r\n");
        }
        return csv.toString();
    }

    /**
     * CSV 칸 하나.
     *  - 쉼표·따옴표·줄바꿈이 있으면 따옴표로 감싸고, 안의 따옴표는 두 번 쓴다 (CSV 규칙)
     *  - = + - @ 로 시작하면 앞에 ' 를 붙인다. 엑셀이 이름 칸의 "=HYPERLINK(...)" 같은 값을
     *    수식으로 실행하지 않게 하기 위해서이다 (CSV 수식 주입 방지)
     */
    static String csvCell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String cell = ("=+-@\t\r".indexOf(value.charAt(0)) >= 0) ? "'" + value : value;
        if (cell.contains(",") || cell.contains("\"") || cell.contains("\n") || cell.contains("\r")) {
            cell = "\"" + cell.replace("\"", "\"\"") + "\"";
        }
        return cell;
    }

    // 검색 조건 → WHERE 조건과 ORDER BY
    private Specification<User> searchSpec(UserSearchCondition condition) {
        LocalDateTime now = LocalDateTime.now();
        return (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            Path<LocalDateTime> lastLoginAt = root.get("lastLoginAt");

            // 검색어: 아이디, 이름, 이메일 중 하나에 들어 있으면 (대소문자 구분 없음)
            String keyword = condition.getKeyword();
            if (keyword != null) {
                // 검색어의 % _ 는 "아무 글자"가 아니라 글자 그대로 찾는다 (\ 를 앞에 붙임)
                String pattern = "%" + keyword.toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                where.add(cb.or(
                        cb.like(cb.lower(root.get("loginId")), pattern, '\\'),
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("email")), pattern, '\\')));
            }
            if (condition.getRole() != null) {
                where.add(cb.equal(root.get("role"), condition.getRole()));
            }
            if (condition.getActivity() == UserSearchCondition.Activity.RECENT) {
                where.add(cb.greaterThanOrEqualTo(lastLoginAt, now.minusDays(UserSearchCondition.RECENT_DAYS)));
            } else if (condition.getActivity() == UserSearchCondition.Activity.INACTIVE) {
                // 한 번도 로그인하지 않은 회원도 포함
                where.add(cb.or(cb.isNull(lastLoginAt), cb.lessThan(lastLoginAt, now.minusDays(UserSearchCondition.INACTIVE_DAYS))));
            }

            // 정렬 (회원 수를 세는 쿼리에는 필요 없다)
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                Path<Long> id = root.get("id");
                switch (condition.getSortOrder()) {
                    case OLDEST -> query.orderBy(cb.asc(id));
                    case NAME -> query.orderBy(cb.asc(root.get("name")), cb.asc(id));
                    // 한 번도 로그인하지 않은 회원(null)은 맨 뒤로. Oracle 은 내림차순에서 null 을 맨 앞에 두므로 아주 옛날 날짜로 바꿔서 비교한다
                    case LAST_LOGIN -> query.orderBy(cb.desc(cb.coalesce(lastLoginAt, LocalDateTime.of(1900, 1, 1, 0, 0))), cb.desc(id));
                    default -> query.orderBy(cb.desc(id));
                }
            }
            return cb.and(where.toArray(new Predicate[0]));
        };
    }

    /**
     * 회원 1명 조회.
     * @throws NotFoundException 해당 번호의 회원이 없는 경우
     */
    public User findById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("회원", id));
    }

    /** 전체 학생 (이름 순) */
    public List<User> findStudents() {
        return userRepository.findByRoleOrderByNameAscIdAsc(UserRole.STUDENT);
    }

    /** 최근 가입한 회원 5명 */
    public List<User> findRecentUsers() {
        return userRepository.findTop5ByOrderByIdDesc();
    }

    /** 회원의 학습 현황 (풀이, 오답노트, 출석) */
    public UserStudyStats getStudyStats(Long userId) {
        return UserStudyStats.builder()
                .solveCount(solveHistoryRepository.countByUserId(userId))
                .correctCount(solveHistoryRepository.countByUserIdAndCorrectTrue(userId))
                .wrongAnswerCount(wrongAnswerRepository.countByUserId(userId))
                .notReviewedCount(wrongAnswerRepository.countByUserIdAndReviewedFalse(userId))
                .attendanceCount(attendanceRepository.countByUserId(userId))
                .lastAttendanceDate(attendanceRepository.findTopByUserIdOrderByAttendanceDateDesc(userId)
                        .map(Attendance::getAttendanceDate)
                        .orElse(null))
                .build();
    }

    /** 회원의 최근 풀이 10개 */
    public List<SolveHistory> findRecentSolves(Long userId) {
        return solveHistoryRepository.findTop10ByUserIdOrderByIdDesc(userId);
    }

    /** 회원이 제출한 모의고사 응시 기록 (최근 순) */
    public List<MockTestAttempt> findMockTestAttempts(Long userId) {
        return attemptRepository.findByUserIdAndSubmittedAtIsNotNullOrderByIdDesc(userId);
    }

    /**
     * 권한 변경. 조회한 Entity 의 값을 바꾸면 변경 감지로 UPDATE 된다.
     *
     * 권한은 로그인할 때 세션에 저장되므로, 그 회원이 로그인 중이면 로그인 세션을 만료시킨다.
     * 그 회원의 다음 요청은 로그인 화면으로 가고, 다시 로그인하면 바뀐 권한이 적용된다.
     * (예: 관리자 → 학생으로 바꿨는데, 로그아웃하기 전까지 관리자 페이지를 계속 쓰는 문제를 막는다)
     *
     * @param adminId 권한을 바꾸는 관리자 번호
     * @throws BusinessException 자기 자신이나 마지막 관리자의 권한을 바꾸려는 경우
     */
    @Transactional
    public void changeRole(Long userId, UserRole role, Long adminId) {
        // 실수로 자신을 학생으로 바꾸면 관리자 페이지에 다시 들어올 수 없게 되므로 막는다
        if (userId.equals(adminId)) {
            throw new BusinessException("자기 자신의 권한은 바꿀 수 없습니다.");
        }

        // 관리자들을 잠근 뒤에 확인한다. 관리자 둘이 서로를 학생으로 바꾸거나, 권한 변경과 탈퇴가 동시에 들어와도
        // 차례로 처리되므로 관리자가 모두 없어지는 일이 생기지 않는다 (UserService.withdraw 와 같은 잠금)
        userRepository.findWithLockByRole(UserRole.ADMIN);
        User user = findById(userId);
        if (user.getRole() == UserRole.ADMIN && role != UserRole.ADMIN
                && !userRepository.existsByRoleAndIdNot(UserRole.ADMIN, userId)) {
            throw new BusinessException("마지막 관리자의 권한은 바꿀 수 없습니다.");
        }

        user.changeRole(role);
        loginService.expireAll(userId);
    }
}
