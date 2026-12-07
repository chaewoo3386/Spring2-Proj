package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.TestLogin;
import com.transfermath.dto.LoginUser;
import com.transfermath.entity.Problem;
import com.transfermath.entity.ProblemReport;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.entity.enums.ReportStatus;
import com.transfermath.entity.enums.ReportType;
import com.transfermath.entity.enums.UserRole;
import com.transfermath.repository.ProblemReportRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.ProblemReportService;

import jakarta.persistence.EntityManager;

/**
 * 문제 오류 신고 화면/요청 테스트 (학생 신고·내 신고 내역, 관리자 목록·처리).
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProblemReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private ProblemReportRepository reportRepository;

    @Autowired
    private ProblemReportService reportService;

    @Autowired
    private EntityManager em;

    private User student;
    private MockHttpSession studentSession;
    private MockHttpSession adminSession;
    private Problem problem;

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_rep_web01", UserRole.STUDENT));
        User admin = userRepository.save(createUser("junit_rep_admin", UserRole.ADMIN));
        studentSession = new MockHttpSession();
        TestLogin.login(studentSession, LoginUser.from(student));
        adminSession = new MockHttpSession();
        TestLogin.login(adminSession, LoginUser.from(admin));
        problem = problemRepository.save(Problem.builder()
                .title("junit 신고 화면 문제").content("$\\lim_{x\\to0} \\frac{\\sin x}{x}$ 의 값은?")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("0").choice2("1").choice3("2").choice4("무한대").answer("2")
                .explanation("junit 비밀 해설").build());
    }

    private User createUser(String loginId, UserRole role) {
        return User.builder()
                .loginId(loginId).password("test-password").name("신고테스트")
                .email(loginId + "@test.com").role(role).build();
    }

    private Long report(String content) {
        return reportService.report(student.getId(), problem.getId(), ReportType.ANSWER, content);
    }

    // ===== 학생 =====

    @Test
    @DisplayName("문제 풀기 화면에 오류 신고 링크가 있다")
    void solvePageHasReportLink() throws Exception {
        mockMvc.perform(get("/problems/{id}", problem.getId()).session(studentSession))
                .andExpect(content().string(containsString("href=\"/problems/" + problem.getId() + "/report\"")));
    }

    @Test
    @DisplayName("신고 화면에는 문제는 보이지만 정답과 해설은 보이지 않는다")
    void formHidesAnswer() throws Exception {
        mockMvc.perform(get("/problems/{id}/report", problem.getId()).session(studentSession))
                .andExpect(status().isOk())
                .andExpect(view().name("report/form"))
                .andExpect(content().string(containsString("junit 신고 화면 문제")))
                .andExpect(content().string(containsString("정답이 틀림")))
                .andExpect(content().string(not(containsString("junit 비밀 해설"))));
    }

    @Test
    @DisplayName("신고하면 내 신고 내역으로 이동하고, 내용이 접수 상태로 보인다")
    void reportAndList() throws Exception {
        mockMvc.perform(post("/problems/{id}/report", problem.getId()).with(csrf()).session(studentSession)
                        .param("type", "PROBLEM").param("content", "보기 4번이 '무한대'가 아니라 '없음'이어야 합니다."))
                .andExpect(redirectedUrl("/reports"))
                .andExpect(flash().attributeExists("successMessage"));

        mockMvc.perform(get("/reports").session(studentSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("junit 신고 화면 문제")))
                .andExpect(content().string(containsString("문제·보기 오류")))
                .andExpect(content().string(containsString("보기 4번이")))
                .andExpect(content().string(containsString("접수")));
    }

    @Test
    @DisplayName("종류를 고르지 않거나 내용이 비어 있으면 신고 화면에 오류 메시지가 나온다")
    void reportValidation() throws Exception {
        mockMvc.perform(post("/problems/{id}/report", problem.getId()).with(csrf()).session(studentSession)
                        .param("content", " "))
                .andExpect(status().isOk())
                .andExpect(view().name("report/form"))
                .andExpect(model().attributeHasFieldErrors("reportForm", "type", "content"));
        assertThat(reportService.findMine(student.getId())).isEmpty();
    }

    @Test
    @DisplayName("처리를 기다리는 신고가 있으면 신고 화면에 안내가 나온다")
    void duplicateReport() throws Exception {
        report("처음 신고");

        mockMvc.perform(post("/problems/{id}/report", problem.getId()).with(csrf()).session(studentSession)
                        .param("type", "ANSWER").param("content", "두 번째 신고"))
                .andExpect(status().isOk())
                .andExpect(view().name("report/form"))
                .andExpect(content().string(containsString("처리를 기다리는 신고가 이미 있습니다")));
    }

    @Test
    @DisplayName("없는 문제는 404, 로그인하지 않으면 로그인 화면으로")
    void missingProblemAndLogin() throws Exception {
        mockMvc.perform(get("/problems/{id}/report", -1L).session(studentSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/reports"))
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("신고 내용에 HTML 태그가 있어도 글자 그대로 보인다 (XSS 방지)")
    void contentIsEscaped() throws Exception {
        Long id = report("<script>alert('x')</script>");

        mockMvc.perform(get("/reports").session(studentSession))
                .andExpect(content().string(containsString("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert('x')</script>"))));
        mockMvc.perform(get("/admin/reports/{id}", id).session(adminSession))
                .andExpect(content().string(not(containsString("<script>alert('x')</script>"))));
    }

    // ===== 관리자 =====

    @Test
    @DisplayName("관리자 신고 목록(기본: 접수)에 신고가 보이고, 대시보드에 처리할 신고 수가 나온다")
    void adminList() throws Exception {
        report("관리자 목록 확인용");

        mockMvc.perform(get("/admin/reports").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/report/list"))
                .andExpect(model().attribute("selectedStatus", "PENDING"))
                .andExpect(content().string(containsString("junit 신고 화면 문제")))
                .andExpect(content().string(containsString("junit_rep_web01")));
        mockMvc.perform(get("/admin").session(adminSession))
                .andExpect(content().string(containsString("처리할 오류 신고")));
    }

    @Test
    @DisplayName("목록의 상태 값이 잘못되면 접수 상태로, ALL 이면 전체")
    void adminListStatusParam() throws Exception {
        mockMvc.perform(get("/admin/reports").param("status", "XYZ").session(adminSession))
                .andExpect(model().attribute("selectedStatus", "PENDING"));
        mockMvc.perform(get("/admin/reports").param("status", "ALL").session(adminSession))
                .andExpect(model().attribute("selectedStatus", "ALL"));
        mockMvc.perform(get("/admin/reports").param("status", "REJECTED").param("page", "2147483647").session(adminSession))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("관리자 상세에는 정답과 해설, 문제 수정 링크가 보인다")
    void adminDetail() throws Exception {
        Long id = report("상세 확인용");

        mockMvc.perform(get("/admin/reports/{id}", id).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("정답: 2번")))
                .andExpect(content().string(containsString("junit 비밀 해설")))
                .andExpect(content().string(containsString("/admin/problems/" + problem.getId() + "/edit")));
        mockMvc.perform(get("/admin/reports/{id}", -1L).session(adminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("신고 내용에 수식 링크 명령을 넣어도 관리자 상세의 수식은 링크·위험한 스타일을 막는 설정으로 그린다")
    void adminDetailMathIsSafe() throws Exception {
        Long id = report("$\\href{javascript:alert(1)}{여기}$ 를 눌러 주세요");

        // 신고 내용은 글자 그대로 출력되고, 수식을 그리는 MathJax 는
        // 링크(\href)를 지우고 안전한 스타일만 남기는 확장(ui/safe)과 함께 불러온다 (fragments/mathjax.html)
        mockMvc.perform(get("/admin/reports/{id}", id).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("$\\href{javascript:alert(1)}{여기}$ 를 눌러 주세요")))
                .andExpect(content().string(containsString("load: ['ui/safe']")))
                .andExpect(content().string(containsString("URLs: 'none'")));
    }

    @Test
    @DisplayName("처리 완료로 저장하면 목록으로 이동하고, 학생의 내 신고 내역에 답변이 보인다")
    void adminProcess() throws Exception {
        Long id = report("정답이 이상해요");

        mockMvc.perform(post("/admin/reports/{id}/process", id).with(csrf()).session(adminSession)
                        .param("status", "RESOLVED").param("reply", "정답을 고쳤습니다. 고맙습니다!"))
                .andExpect(redirectedUrl("/admin/reports"))
                .andExpect(flash().attribute("successMessage", "신고 " + id + "번을 '처리 완료'(으)로 처리했습니다."));

        em.flush();
        em.clear();
        ProblemReport processed = reportRepository.findById(id).orElseThrow();
        assertThat(processed.getStatus()).isEqualTo(ReportStatus.RESOLVED);

        mockMvc.perform(get("/reports").session(studentSession))
                .andExpect(content().string(containsString("처리 완료")))
                .andExpect(content().string(containsString("정답을 고쳤습니다. 고맙습니다!")));
    }

    @Test
    @DisplayName("이유 없이 반려하면 상세 화면에 오류 메시지가 나오고 상태는 그대로")
    void adminRejectWithoutReply() throws Exception {
        Long id = report("반려 테스트");

        mockMvc.perform(post("/admin/reports/{id}/process", id).with(csrf()).session(adminSession)
                        .param("status", "REJECTED").param("reply", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/report/detail"))
                .andExpect(content().string(containsString("반려할 때는")));
        assertThat(reportService.findById(id).getStatus()).isEqualTo(ReportStatus.PENDING);
    }

    @Test
    @DisplayName("학생은 관리자 신고 화면에 들어갈 수 없다 (403)")
    void studentCannotAccessAdmin() throws Exception {
        Long id = report("권한 테스트");
        mockMvc.perform(get("/admin/reports").session(studentSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/reports/{id}/process", id).with(csrf()).session(studentSession)
                        .param("status", "RESOLVED"))
                .andExpect(status().isForbidden());
    }
}
