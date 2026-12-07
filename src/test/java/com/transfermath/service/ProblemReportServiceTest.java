package com.transfermath.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.dto.form.SignupRequest;
import com.transfermath.entity.Problem;
import com.transfermath.entity.ProblemReport;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.entity.enums.ReportStatus;
import com.transfermath.entity.enums.ReportType;
import com.transfermath.exception.BusinessException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.ProblemReportRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * 문제 오류 신고 테스트 (신고, 중복 신고, 관리자 처리, 회원 탈퇴·문제 삭제 시 함께 삭제).
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@Transactional
class ProblemReportServiceTest {

    @Autowired
    private ProblemReportService reportService;

    @Autowired
    private ProblemReportRepository reportRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private ProblemService problemService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private User otherStudent;
    private Problem problem;

    @BeforeEach
    void setUp() {
        student = userRepository.findById(userService.signup(signup("junit_report01"))).orElseThrow();
        otherStudent = userRepository.findById(userService.signup(signup("junit_report02"))).orElseThrow();
        problem = problemRepository.save(Problem.builder()
                .title("junit 신고 문제").content("$1+1$ 의 값은?")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("3").build());
    }

    private SignupRequest signup(String loginId) {
        SignupRequest request = new SignupRequest();
        request.setLoginId(loginId);
        request.setPassword("password123");
        request.setPasswordConfirm("password123");
        request.setName("신고학생");
        request.setEmail(loginId + "@test.com");
        return request;
    }

    private ProblemReport reload(Long id) {
        em.flush();
        em.clear();
        return reportRepository.findById(id).orElseThrow();
    }

    @Test
    @DisplayName("신고하면 접수 상태로 저장되고, 내용의 앞뒤 공백은 지운다")
    void report() {
        Long id = reportService.report(student.getId(), problem.getId(), ReportType.ANSWER, "  정답은 2 입니다.  ");

        ProblemReport saved = reload(id);
        assertThat(saved.getStatus()).isEqualTo(ReportStatus.PENDING);
        assertThat(saved.getType()).isEqualTo(ReportType.ANSWER);
        assertThat(saved.getContent()).isEqualTo("정답은 2 입니다.");
        assertThat(saved.getUser().getId()).isEqualTo(student.getId());
        assertThat(saved.getProblem().getId()).isEqualTo(problem.getId());
        assertThat(saved.getProcessedAt()).isNull();
    }

    @Test
    @DisplayName("같은 문제에 처리를 기다리는 신고가 있으면 다시 신고할 수 없고, 처리된 뒤에는 다시 신고할 수 있다")
    void duplicatePendingReport() {
        Long first = reportService.report(student.getId(), problem.getId(), ReportType.ANSWER, "정답 오류");

        assertThatThrownBy(() -> reportService.report(student.getId(), problem.getId(), ReportType.EXPLANATION, "해설도 이상해요"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("처리를 기다리는 신고");
        // 다른 학생은 같은 문제를 신고할 수 있다
        reportService.report(otherStudent.getId(), problem.getId(), ReportType.ANSWER, "저도 정답이 이상해요");

        reportService.process(first, ReportStatus.RESOLVED, "고쳤습니다.");
        reportService.report(student.getId(), problem.getId(), ReportType.EXPLANATION, "해설도 이상해요");
        assertThat(reportService.findMine(student.getId())).hasSize(2);
    }

    @Test
    @DisplayName("없는 문제는 신고할 수 없다")
    void reportMissingProblem() {
        assertThatThrownBy(() -> reportService.report(student.getId(), -1L, ReportType.OTHER, "내용"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("처리 완료: 상태·답변·처리 시각이 저장된다. 답변이 비어 있으면 null")
    void processResolved() {
        Long id = reportService.report(student.getId(), problem.getId(), ReportType.ANSWER, "정답 오류");

        reportService.process(id, ReportStatus.RESOLVED, "  정답을 2로 고쳤습니다. ");
        ProblemReport processed = reload(id);
        assertThat(processed.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(processed.getAdminReply()).isEqualTo("정답을 2로 고쳤습니다.");
        assertThat(processed.getProcessedAt()).isNotNull();

        reportService.process(id, ReportStatus.RESOLVED, "   ");
        assertThat(reload(id).getAdminReply()).isNull();
    }

    @Test
    @DisplayName("반려할 때는 답변(이유)이 있어야 하고, 접수 상태로 되돌릴 수는 없다")
    void processRules() {
        Long id = reportService.report(student.getId(), problem.getId(), ReportType.ANSWER, "정답 오류");

        assertThatThrownBy(() -> reportService.process(id, ReportStatus.REJECTED, " "))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("이유");
        assertThatThrownBy(() -> reportService.process(id, ReportStatus.PENDING, "다시 접수"))
                .isInstanceOf(BusinessException.class);

        reportService.process(id, ReportStatus.REJECTED, "정답 3이 맞습니다. 1+1+1 문제입니다.");
        assertThat(reload(id).getStatus()).isEqualTo(ReportStatus.REJECTED);
    }

    @Test
    @DisplayName("관리자 목록은 상태별로 거르고, 상태별 개수를 센다")
    void findPageAndCounts() {
        long pendingBefore = reportService.countPending();
        Long a = reportService.report(student.getId(), problem.getId(), ReportType.ANSWER, "a");
        reportService.report(otherStudent.getId(), problem.getId(), ReportType.DISPLAY, "b");
        reportService.process(a, ReportStatus.RESOLVED, null);

        assertThat(reportService.countPending()).isEqualTo(pendingBefore + 1);
        assertThat(reportService.findPage(ReportStatus.PENDING, 0).getContent())
                .allMatch(ProblemReport::isPending)
                .extracting(ProblemReport::getContent).contains("b").doesNotContain("a");
        assertThat(reportService.findPage(ReportStatus.RESOLVED, 0).getContent())
                .extracting(ProblemReport::getId).contains(a);
        assertThat(reportService.findPage(null, 0).getContent()).extracting(ProblemReport::getContent).contains("a", "b");
        assertThat(reportService.findPage(null, Integer.MAX_VALUE).getContent()).isEmpty(); // 아주 큰 페이지 번호도 오류 없음
        assertThat(reportService.countByStatus()).containsKeys(ReportStatus.values());
    }

    @Test
    @DisplayName("내 신고 내역에는 내 신고만, 같은 문제의 다른 신고에는 자기 자신이 빠진다")
    void mineAndOthers() {
        Long mine = reportService.report(student.getId(), problem.getId(), ReportType.ANSWER, "내 신고");
        Long other = reportService.report(otherStudent.getId(), problem.getId(), ReportType.ANSWER, "다른 학생 신고");

        assertThat(reportService.findMine(student.getId())).extracting(ProblemReport::getId).containsExactly(mine);
        assertThat(reportService.findOthers(reportService.findById(mine))).extracting(ProblemReport::getId).containsExactly(other);
        assertThatThrownBy(() -> reportService.findById(-1L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("회원이 탈퇴하면 그 회원의 신고도 삭제된다")
    void withdrawDeletesReports() {
        Long id = reportService.report(student.getId(), problem.getId(), ReportType.ANSWER, "탈퇴 전 신고");
        em.flush();

        userService.withdraw(student.getId(), "password123");
        em.flush();
        em.clear();

        assertThat(reportRepository.findById(id)).isEmpty();
    }

    @Test
    @DisplayName("다른 곳에서 쓰지 않는 문제를 삭제하면 그 문제의 신고도 함께 삭제된다")
    void deleteProblemDeletesReports() {
        Long id = reportService.report(student.getId(), problem.getId(), ReportType.ANSWER, "삭제될 문제");
        em.flush();

        problemService.delete(problem.getId());
        em.flush();
        em.clear();

        assertThat(problemRepository.findById(problem.getId())).isEmpty();
        assertThat(reportRepository.findById(id)).isEmpty();
    }
}
