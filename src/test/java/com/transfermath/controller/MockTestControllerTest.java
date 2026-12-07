package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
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

import java.time.LocalDateTime;
import java.util.Map;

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
import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.MockTestProblem;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;

import jakarta.persistence.EntityManager;

/**
 * 학생 모의고사 화면/요청 테스트. 시험 시작 → 시험 화면 → 제출 → 결과 화면 흐름을 확인한다.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MockTestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private MockTestRepository mockTestRepository;

    @Autowired
    private MockTestAttemptRepository attemptRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private MockHttpSession session;
    private MockTest mockTest; // 1번 객관식(정답 2번) 4점, 2번 주관식(정답 3/7) 6점 / 60분

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_mock_web01"));
        session = loginSession(student);

        Problem choice = problemRepository.save(Problem.builder()
                .title("junit 모의고사 객관식").content("junit 객관식 본문")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("보기A").choice2("보기B").choice3("보기C").choice4("보기D").answer("2")
                .explanation("junit 객관식 해설").build());
        Problem shortAnswer = problemRepository.save(Problem.builder()
                .title("junit 모의고사 주관식").content("junit 주관식 본문")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("3/7").explanation("junit 주관식 해설").build());

        mockTest = MockTest.builder().title("junit 화면 모의고사").description("junit 안내").timeLimitMinutes(60).build();
        mockTest.addProblem(choice, 1, 4);
        mockTest.addProblem(shortAnswer, 2, 6);
        mockTestRepository.save(mockTest);
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("테스트학생")
                .email(loginId + "@test.com").build();
    }

    private MockHttpSession loginSession(User user) {
        MockHttpSession loginSession = new MockHttpSession();
        TestLogin.login(loginSession, LoginUser.from(user));
        return loginSession;
    }

    private MockTestProblem item(int index) {
        return mockTest.getProblems().get(index);
    }

    // 시험 시작 → 응시 화면 주소 (/mock-tests/attempts/{id})
    private String start() throws Exception {
        return mockMvc.perform(post("/mock-tests/" + mockTest.getId() + "/start").with(csrf()).session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
    }

    // ===== 목록 / 안내 =====

    @Test
    @DisplayName("로그인하지 않으면 모의고사에 접근할 수 없다")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/mock-tests"))
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("목록에 모의고사의 문항 수, 총점, 제한 시간이 나오고, 응시 전이면 '미응시'")
    void list() throws Exception {
        mockMvc.perform(get("/mock-tests").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("mock-test/list"))
                .andExpect(content().string(containsString("junit 화면 모의고사")))
                .andExpect(content().string(containsString("2문항")))
                .andExpect(content().string(containsString("10점")))
                .andExpect(content().string(containsString("60분")))
                .andExpect(content().string(containsString("미응시")));
    }

    @Test
    @DisplayName("안내 화면에 응시 안내와 '시험 시작' 버튼이 나온다")
    void detail() throws Exception {
        mockMvc.perform(get("/mock-tests/" + mockTest.getId()).session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("mock-test/detail"))
                .andExpect(content().string(containsString("junit 안내")))
                .andExpect(content().string(containsString("시험 시작")))
                .andExpect(content().string(containsString("아직 응시한 기록이 없습니다.")));
    }

    @Test
    @DisplayName("없는 모의고사는 404")
    void notFound() throws Exception {
        mockMvc.perform(get("/mock-tests/-1").session(session))
                .andExpect(status().isNotFound());
    }

    // ===== 시험 =====

    @Test
    @DisplayName("시험을 시작하면 시험 화면이 나오고, 정답과 해설은 보이지 않는다")
    void startAndExam() throws Exception {
        String examUrl = start();
        assertThat(examUrl).startsWith("/mock-tests/attempts/");

        mockMvc.perform(get(examUrl).session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("mock-test/exam"))
                .andExpect(content().string(containsString("junit 객관식 본문")))
                .andExpect(content().string(containsString("junit 주관식 본문")))
                .andExpect(content().string(containsString("name=\"answers[" + item(0).getId() + "]\"")))
                .andExpect(content().string(containsString("data-remaining=")))
                .andExpect(content().string(containsString("data-keep-alive-url=\"/keep-alive\"")))  // 시험 중 로그인 유지
                .andExpect(content().string(not(containsString("junit 객관식 해설"))))
                .andExpect(content().string(not(containsString("3/7"))));
    }

    @Test
    @DisplayName("안내 화면에 시험 규칙(이탈 기록, 복사·인쇄 불가, 화면 캡처 금지)이 나온다")
    void detailShowsExamRules() throws Exception {
        mockMvc.perform(get("/mock-tests/" + mockTest.getId()).session(session))
                .andExpect(content().string(containsString("시험 규칙")))
                .andExpect(content().string(containsString("이탈 횟수가 기록</strong>되고, 관리자가 확인합니다.")))
                .andExpect(content().string(containsString("이탈이 <strong>3회</strong>가 되면")))
                .andExpect(content().string(containsString("<strong>시험이 자동 제출</strong>됩니다.")))
                .andExpect(content().string(containsString("시험 화면의 문제는 복사하거나 인쇄할 수 없습니다.")))
                .andExpect(content().string(containsString("화면 캡처와 휴대폰 촬영은 금지합니다. 화면 캡처를 시도하면 문제가 가려지고 이탈로 기록됩니다.")));
    }

    @Test
    @DisplayName("시험 화면에 이탈 횟수, 이탈 안내 창, 복사·오른쪽 버튼 메뉴·인쇄 제한, 인쇄용 안내 문구가 들어 있다")
    void examPageProtection() throws Exception {
        mockMvc.perform(get(start()).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<body class=\"exam-page\">")))         // 글자 선택 막기, 인쇄 제한 (style.css)
                .andExpect(content().string(containsString("data-math-menu=\"off\"")))           // 수식 오른쪽 버튼 메뉴 끄기
                .andExpect(content().string(containsString("이탈 <strong id=\"leave-count\">0</strong>회")))
                // 이탈하는 순간 시험 화면을 덮는 안내 창 (스크립트가 showModal 로 띄운다)
                .andExpect(content().string(containsString("<dialog id=\"leave-dialog\" class=\"leave-dialog\">")))
                .andExpect(content().string(containsString("시험 중에는 화면을 이탈할 수 없습니다")))
                .andExpect(content().string(containsString("시험으로 돌아가기")))
                .andExpect(content().string(containsString("leaveDialog.showModal()")))
                // 이탈 3회면 자동 제출 (안내 문구와 스크립트에 넘기는 제한 값)
                .andExpect(content().string(containsString("이탈이 3회가 되면 시험이 자동으로 제출됩니다.")))
                .andExpect(content().string(containsString("data-leave-limit=\"3\"")))
                // 화면 캡처 막기: Windows/Command 키를 누르는 동안 문제 가리기, Print Screen 감지
                .andExpect(content().string(containsString("document.body.classList.toggle('capture-guard', on)")))
                .andExpect(content().string(containsString("event.key === 'PrintScreen'")))
                .andExpect(content().string(containsString("시험 화면은 인쇄할 수 없습니다.")))
                .andExpect(content().string(containsString("'contextmenu'")))
                .andExpect(content().string(containsString("['selectstart', 'copy', 'cut']")))
                .andExpect(content().string(containsString("event.key.toLowerCase() === 'p'")))  // Ctrl+P
                .andExpect(content().string(containsString("'visibilitychange'")));              // 이탈 감지
    }

    @Test
    @DisplayName("시험 중에 안내 화면으로 돌아가면 '이어서 풀기'가 나오고, 다시 시작해도 같은 응시로 이동한다")
    void resume() throws Exception {
        String examUrl = start();

        mockMvc.perform(get("/mock-tests/" + mockTest.getId()).session(session))
                .andExpect(content().string(containsString("이어서 풀기")))
                .andExpect(content().string(containsString("진행 중")));

        assertThat(start()).isEqualTo(examUrl);
    }

    @Test
    @DisplayName("제출하면 결과 화면에 점수, 문항별 결과, 해설이 나온다")
    void submitAndResult() throws Exception {
        String examUrl = start();

        mockMvc.perform(post(examUrl + "/submit").with(csrf()).session(session)
                        .param("answers[" + item(0).getId() + "]", "2")     // 정답 4점
                        .param("answers[" + item(1).getId() + "]", "0.3")) // 오답
                .andExpect(redirectedUrl(examUrl));

        mockMvc.perform(get(examUrl).session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("mock-test/result"))
                .andExpect(model().attribute("attempt", hasProperty("score", is(4))))
                .andExpect(content().string(containsString("오답노트에 추가했습니다")))
                .andExpect(content().string(containsString("junit 주관식 해설")));
    }

    @Test
    @DisplayName("제출한 뒤 안내 화면에 점수와 결과 보기 링크가 나오고, 목록에는 최고 점수가 나온다")
    void afterSubmit() throws Exception {
        String examUrl = start();
        mockMvc.perform(post(examUrl + "/submit").with(csrf()).session(session)
                .param("answers[" + item(0).getId() + "]", "2")
                .param("answers[" + item(1).getId() + "]", "3/7"));

        mockMvc.perform(get("/mock-tests/" + mockTest.getId()).session(session))
                .andExpect(content().string(containsString("제출 완료")))
                .andExpect(content().string(containsString("10 / 10점")))
                .andExpect(content().string(containsString("href=\"" + examUrl + "\"")));

        mockMvc.perform(get("/mock-tests").session(session))
                .andExpect(model().attribute("bestScores", Map.of(mockTest.getId(), 10)));
    }

    @Test
    @DisplayName("시간이 지난 응시는 제출되지 않고, 화면에 들어가면 안내 화면으로 돌아간다")
    void timeOver() throws Exception {
        MockTestAttempt expired = attemptRepository.save(MockTestAttempt.builder()
                .user(student).mockTest(mockTest).startedAt(LocalDateTime.now().minusMinutes(90)).build());
        String attemptUrl = "/mock-tests/attempts/" + expired.getId();

        mockMvc.perform(post(attemptUrl + "/submit").with(csrf()).session(session)
                        .param("answers[" + item(0).getId() + "]", "2"))
                .andExpect(redirectedUrl("/mock-tests/" + mockTest.getId()))
                .andExpect(flash().attribute("errorMessage", "제한 시간이 지나 답안이 제출되지 않았습니다. 다시 응시해 주세요."));

        mockMvc.perform(get(attemptUrl).session(session))
                .andExpect(redirectedUrl("/mock-tests/" + mockTest.getId()))
                .andExpect(flash().attribute("errorMessage", "제한 시간이 지나 제출되지 않은 시험입니다."));

        mockMvc.perform(get("/mock-tests/" + mockTest.getId()).session(session))
                .andExpect(content().string(containsString("시간 초과 (미제출)")));
    }

    @Test
    @DisplayName("다른 회원의 응시 화면/결과는 볼 수 없다 (404)")
    void otherUsersAttempt() throws Exception {
        String examUrl = start();
        User other = userRepository.save(createUser("junit_mock_web02"));

        mockMvc.perform(get(examUrl).session(loginSession(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(examUrl + "/submit").with(csrf()).session(loginSession(other)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("거의 동시에 두 번 제출되어 UNIQUE 제약 오류가 나면, 오류 화면 대신 결과 화면으로 보낸다")
    void concurrentSubmit() throws Exception {
        String examUrl = start();
        // 첫 번째 요청이 답안을 이미 저장했지만, 두 번째 요청은 아직 "제출 전"으로 읽은 상황을 만든다
        Long attemptId = Long.valueOf(examUrl.substring(examUrl.lastIndexOf('/') + 1));
        attemptRepository.findById(attemptId).orElseThrow().addAnswer(item(0), "2", true);
        em.flush();
        em.clear();

        mockMvc.perform(post(examUrl + "/submit").with(csrf()).session(session)
                        .param("answers[" + item(0).getId() + "]", "2"))
                .andExpect(redirectedUrl(examUrl));
    }

    @Test
    @DisplayName("메인 화면에 모의고사 메뉴가 있다")
    void indexMenu() throws Exception {
        mockMvc.perform(get("/").session(session))
                .andExpect(content().string(containsString("href=\"/mock-tests\"")))
                .andExpect(content().string(not(containsString("href=\"/admin/mock-tests\"")))); // 학생에게는 관리 메뉴 없음
    }
}
