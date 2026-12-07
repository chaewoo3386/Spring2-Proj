package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.MockTestAttemptService;

import jakarta.persistence.EntityManager;

/**
 * 제출 전 답 자동 저장 테스트 (POST /mock-tests/attempts/{id}/answers).
 * 시험 화면 스크립트가 보내는 답이 저장되고, 시험 화면을 다시 열면(새로고침, 이어서 풀기) 채워져 나오는지,
 * 진행 중인 본인 응시만 저장되는지, 이탈 제한으로 서버가 제출할 때 저장된 답으로 채점되는지 확인한다.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MockTestDraftAnswerControllerTest {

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
    private MockTestAttemptService attemptService;

    @Autowired
    private EntityManager em;

    private User student;
    private MockHttpSession session;
    private MockTest mockTest; // 1번 객관식(정답 2번) 4점, 2번 주관식(정답 3/7) 6점 / 60분
    private Long choiceItemId;
    private Long shortItemId;

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_draft_web01"));
        session = loginSession(student);

        Problem choice = problemRepository.save(Problem.builder()
                .title("junit 자동 저장 객관식").content("junit 자동 저장 객관식 본문")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("보기A").choice2("보기B").choice3("보기C").choice4("보기D").answer("2").build());
        Problem shortAnswer = problemRepository.save(Problem.builder()
                .title("junit 자동 저장 주관식").content("junit 자동 저장 주관식 본문")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.SHORT_ANSWER)
                .answer("3/7").build());

        mockTest = MockTest.builder().title("junit 자동 저장 모의고사").timeLimitMinutes(60).build();
        mockTest.addProblem(choice, 1, 4);
        mockTest.addProblem(shortAnswer, 2, 6);
        mockTestRepository.save(mockTest);
        choiceItemId = mockTest.getProblems().get(0).getId();
        shortItemId = mockTest.getProblems().get(1).getId();
    }

    private User createUser(String loginId) {
        return User.builder()
                .loginId(loginId).password("test-password").name("자동저장학생")
                .email(loginId + "@test.com").build();
    }

    private MockHttpSession loginSession(User user) {
        MockHttpSession loginSession = new MockHttpSession();
        TestLogin.login(loginSession, LoginUser.from(user));
        return loginSession;
    }

    // 시험 시작 → 응시 번호
    private Long start() throws Exception {
        String url = mockMvc.perform(post("/mock-tests/" + mockTest.getId() + "/start").with(csrf()).session(session))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        return Long.valueOf(url.substring(url.lastIndexOf('/') + 1));
    }

    private String answersUrl(Long attemptId) {
        return "/mock-tests/attempts/" + attemptId + "/answers";
    }

    // DB 에 저장된 자동 저장 답 (영속성 컨텍스트를 비우고 다시 읽는다)
    private Map<Long, String> draftInDb(Long attemptId) {
        em.flush();
        em.clear();
        return attemptService.findDraftAnswers(attemptRepository.findById(attemptId).orElseThrow());
    }

    @Test
    @DisplayName("입력한 답을 보내면 저장되고, 시험 화면을 다시 열면 고른 보기와 입력한 답이 채워져 나온다")
    void saveAndRestore() throws Exception {
        Long attemptId = start();

        // 시험 폼 내용을 그대로 보낸다 (CSRF 토큰은 폼의 _csrf 값)
        mockMvc.perform(post(answersUrl(attemptId)).with(csrf()).session(session)
                        .param("answers[" + choiceItemId + "]", "2")
                        .param("answers[" + shortItemId + "]", " 3/7 "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(true));

        assertThat(draftInDb(attemptId)).containsExactlyInAnyOrderEntriesOf(Map.of(choiceItemId, "2", shortItemId, "3/7"));

        mockMvc.perform(get("/mock-tests/attempts/" + attemptId).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "name=\"answers[" + choiceItemId + "]\" value=\"2\" checked=\"checked\"")))
                .andExpect(content().string(not(containsString(
                        "name=\"answers[" + choiceItemId + "]\" value=\"1\" checked=\"checked\""))))
                .andExpect(content().string(containsString("value=\"3/7\" placeholder=")))
                .andExpect(content().string(containsString(
                        "data-answers-url=\"" + answersUrl(attemptId) + "\"")));
    }

    @Test
    @DisplayName("저장할 때마다 지금까지 입력한 답 전체로 바꾼다 (지운 답은 사라진다)")
    void replacesWholeDraft() throws Exception {
        Long attemptId = start();
        mockMvc.perform(post(answersUrl(attemptId)).with(csrf()).session(session)
                .param("answers[" + choiceItemId + "]", "2")
                .param("answers[" + shortItemId + "]", "1/2"));

        mockMvc.perform(post(answersUrl(attemptId)).with(csrf()).session(session)
                        .param("answers[" + shortItemId + "]", "3/7"))
                .andExpect(jsonPath("$.saved").value(true));

        assertThat(draftInDb(attemptId)).containsExactlyEntriesOf(Map.of(shortItemId, "3/7"));
    }

    @Test
    @DisplayName("이 모의고사의 문항이 아닌 값과 빈 답은 저장하지 않고, 200자가 넘는 답은 200자로 자른다")
    void cleansAnswers() throws Exception {
        Long attemptId = start();

        mockMvc.perform(post(answersUrl(attemptId)).with(csrf()).session(session)
                        .param("answers[" + choiceItemId + "]", "   ")
                        .param("answers[" + shortItemId + "]", "1".repeat(250))
                        .param("answers[999999999]", "2"))
                .andExpect(jsonPath("$.saved").value(true));

        Map<Long, String> draft = draftInDb(attemptId);
        assertThat(draft).containsOnlyKeys(shortItemId);
        assertThat(draft.get(shortItemId)).hasSize(200);
    }

    @Test
    @DisplayName("CSRF 토큰이 없는 저장 요청은 403 으로 거부되고 저장되지 않는다")
    void requiresCsrfToken() throws Exception {
        Long attemptId = start();

        mockMvc.perform(post(answersUrl(attemptId)).session(session)
                        .param("answers[" + choiceItemId + "]", "2"))
                .andExpect(status().isForbidden());

        assertThat(draftInDb(attemptId)).isEmpty();
    }

    @Test
    @DisplayName("다른 회원의 응시에는 답을 저장할 수 없다 (404)")
    void otherStudentsAttempt() throws Exception {
        Long attemptId = start();
        MockHttpSession other = loginSession(userRepository.save(createUser("junit_draft_web02")));

        mockMvc.perform(post(answersUrl(attemptId)).with(csrf()).session(other)
                        .param("answers[" + choiceItemId + "]", "2"))
                .andExpect(status().isNotFound());

        assertThat(draftInDb(attemptId)).isEmpty();
    }

    @Test
    @DisplayName("제출한 뒤에는 저장하지 않는다 (saved=false), 제출 화면의 답으로 채점된다")
    void notSavedAfterSubmit() throws Exception {
        Long attemptId = start();
        mockMvc.perform(post(answersUrl(attemptId)).with(csrf()).session(session)
                .param("answers[" + choiceItemId + "]", "1"));

        // 제출할 때는 폼의 답(2번, 정답)으로 채점한다
        mockMvc.perform(post("/mock-tests/attempts/" + attemptId + "/submit").with(csrf()).session(session)
                        .param("answers[" + choiceItemId + "]", "2"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post(answersUrl(attemptId)).with(csrf()).session(session)
                        .param("answers[" + choiceItemId + "]", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(false));

        assertThat(draftInDb(attemptId)).containsExactlyEntriesOf(Map.of(choiceItemId, "1"));
        assertThat(attemptRepository.findById(attemptId).orElseThrow().getScore()).isEqualTo(4);
    }

    @Test
    @DisplayName("제한 시간이 지난 응시는 저장하지 않는다")
    void notSavedAfterTimeOver() throws Exception {
        MockTestAttempt expired = attemptRepository.saveAndFlush(MockTestAttempt.builder()
                .user(student).mockTest(mockTest).startedAt(LocalDateTime.now().minusMinutes(90)).build());

        mockMvc.perform(post(answersUrl(expired.getId())).with(csrf()).session(session)
                        .param("answers[" + choiceItemId + "]", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(false));

        assertThat(draftInDb(expired.getId())).isEmpty();
    }

    @Test
    @DisplayName("이탈 제한이 된 응시를 다시 열어 서버가 제출할 때, 자동 저장된 답으로 채점한다")
    void leaveLimitSubmitUsesDraft() throws Exception {
        Long attemptId = start();
        mockMvc.perform(post(answersUrl(attemptId)).with(csrf()).session(session)
                .param("answers[" + choiceItemId + "]", "2")        // 정답 (4점)
                .param("answers[" + shortItemId + "]", "1/2"));     // 오답
        for (int i = 0; i < MockTestAttempt.MAX_LEAVE_COUNT; i++) {
            mockMvc.perform(post("/mock-tests/attempts/" + attemptId + "/leave").with(csrf().asHeader()).session(session));
        }

        String examUrl = "/mock-tests/attempts/" + attemptId;
        mockMvc.perform(get(examUrl).session(session))
                .andExpect(redirectedUrl(examUrl));

        em.flush();
        em.clear();
        MockTestAttempt submitted = attemptRepository.findById(attemptId).orElseThrow();
        assertThat(submitted.isSubmitted()).isTrue();
        assertThat(submitted.getScore()).isEqualTo(4);
        assertThat(submitted.getCorrectCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("시험 안내에 입력한 답이 자동 저장된다고 나온다")
    void detailShowsAutoSaveRule() throws Exception {
        mockMvc.perform(get("/mock-tests/" + mockTest.getId()).session(session))
                .andExpect(content().string(containsString(
                        "입력한 답은 자동으로 저장됩니다. 제출 전에 화면을 닫거나 새로고침해도 이어서 풀면 입력한 답이 그대로 남아 있습니다.")));
    }
}
