package com.transfermath.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.form.SignupRequest;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.exception.BusinessException;
import com.transfermath.repository.AttendanceRepository;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.ProblemReportRepository;
import com.transfermath.repository.SolveHistoryRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.repository.WrongAnswerRepository;

import lombok.RequiredArgsConstructor;

/**
 * 회원 관련 비즈니스 로직. (회원가입, 회원 탈퇴)
 */
@Service
@RequiredArgsConstructor // final 필드를 받는 생성자를 만들어서 Spring이 Bean을 주입한다
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    // 회원 탈퇴할 때 함께 지우는 학습 기록
    private final SolveHistoryRepository solveHistoryRepository;
    private final WrongAnswerRepository wrongAnswerRepository;
    private final ProblemReportRepository problemReportRepository;
    private final AttendanceRepository attendanceRepository;
    private final MockTestAttemptRepository mockTestAttemptRepository;
    private final LoginService loginService;

    /**
     * 회원가입.
     * 아이디/이메일 중복을 확인한 뒤, 비밀번호를 BCrypt 로 암호화해서 학생(STUDENT) 권한으로 저장한다.
     *
     * @return 저장된 회원의 id
     * @throws BusinessException 아이디 또는 이메일이 이미 사용 중인 경우
     *                           (field 에 문제가 된 입력칸 이름 "loginId" 또는 "email" 이 들어간다)
     */
    @Transactional
    public Long signup(SignupRequest request) {
        if (userRepository.existsByLoginId(request.getLoginId())) {
            throw new BusinessException("loginId", "이미 사용 중인 아이디입니다.");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BusinessException("email", "이미 사용 중인 이메일입니다.");
        }

        User user = User.builder()
                .loginId(request.getLoginId())
                .password(passwordEncoder.encode(request.getPassword())) // 원래 비밀번호는 저장하지 않는다
                .name(request.getName())
                .email(request.getEmail())
                .role(UserRole.STUDENT)
                .build();

        try {
            return userRepository.saveAndFlush(user).getId(); // INSERT 를 지금 실행해서 UNIQUE 제약조건 위반을 여기서 확인한다
        } catch (DataIntegrityViolationException e) {
            // 위의 중복 확인을 통과했는데 그사이 같은 아이디/이메일이 먼저 저장된 경우
            // (가입 버튼을 두 번 눌러 같은 요청이 거의 동시에 온 경우 등): 오류 화면 대신 입력칸에 중복 안내를 표시한다
            String constraint = String.valueOf(e.getMostSpecificCause().getMessage()).toUpperCase();
            if (constraint.contains("UK_USERS_EMAIL")) {
                throw new BusinessException("email", "이미 사용 중인 이메일입니다.");
            }
            throw new BusinessException("loginId", "이미 사용 중인 아이디입니다.");
        }
    }

    // 로그인(아이디/비밀번호 확인)은 Spring Security 가 처리한다. (LoginService, SecurityConfig 참고)

    /**
     * 마지막 관리자인지 확인한다. (관리자이고, 다른 관리자가 없는 경우)
     * 관리자가 모두 탈퇴하면 문제와 모의고사를 관리할 사람이 없어지므로, 마지막 관리자는 탈퇴할 수 없다.
     */
    public boolean isLastAdmin(Long userId) {
        return userRepository.findById(userId).orElseThrow().getRole() == UserRole.ADMIN
                && !userRepository.existsByRoleAndIdNot(UserRole.ADMIN, userId);
    }

    /**
     * 회원 탈퇴.
     * 비밀번호로 본인인지 확인한 뒤, 회원의 학습 기록과 회원 정보를 모두 삭제한다. (되돌릴 수 없음)
     * 다른 브라우저에서 로그인 중인 세션도 만료시킨다. (지금 브라우저의 로그아웃은 Controller 에서 한다)
     *
     * @throws BusinessException 마지막 관리자이거나 비밀번호가 맞지 않는 경우
     */
    @Transactional
    public void withdraw(Long userId, String password) {
        User user = userRepository.findById(userId).orElseThrow();
        if (user.getRole() == UserRole.ADMIN) {
            // 관리자들을 잠근 뒤에 확인한다. 관리자 2명이 동시에 탈퇴하면 한 명은 앞사람이 끝날 때까지 기다렸다가
            // 바뀐 상태로 확인하므로, 둘 다 탈퇴되어 관리자가 없어지는 일이 생기지 않는다
            userRepository.findWithLockByRole(UserRole.ADMIN);
            if (isLastAdmin(userId)) {
                throw new BusinessException("마지막 관리자는 탈퇴할 수 없습니다. 다른 회원을 관리자로 바꾼 뒤 탈퇴해 주세요.");
            }
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new BusinessException("비밀번호가 맞지 않습니다.");
        }

        // 학습 기록이 회원을 참조하고 있으므로(외래키) 학습 기록을 먼저 지우고 회원을 지운다
        mockTestAttemptRepository.deleteByUserId(userId); // 문항별 답안도 함께 삭제된다 (cascade)
        wrongAnswerRepository.deleteByUserId(userId);
        problemReportRepository.deleteByUserId(userId);
        solveHistoryRepository.deleteByUserId(userId);
        attendanceRepository.deleteByUserId(userId);
        userRepository.delete(user);

        loginService.expireAll(userId);
    }
}
