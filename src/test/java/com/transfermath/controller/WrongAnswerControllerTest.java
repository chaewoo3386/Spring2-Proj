package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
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

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.transfermath.TestLogin;
import com.transfermath.dto.LoginUser;
import com.transfermath.entity.Problem;
import com.transfermath.entity.User;
import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;
import com.transfermath.repository.ProblemRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.repository.WrongAnswerRepository;

import jakarta.persistence.EntityManager;

/**
 * 오답노트 화면/요청 테스트. 실제로 답을 제출해서 오답노트가 만들어지는 흐름까지 확인한다.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WrongAnswerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @Autowired
    private WrongAnswerRepository wrongAnswerRepository;

    @Autowired
    private EntityManager em;

    private User student;
    private MockHttpSession session;
    private Problem problem; // 객관식, 정답 2번

    @BeforeEach
    void setUp() {
        student = userRepository.save(createUser("junit_note_web01"));
        session = loginSession(student);
        problem = problemRepository.save(Problem.builder()
                .title("junit 오답노트 화면 문제").content("$\\int_0^1 x^2\\,dx$ 의 값은?")
                .subject(MathSubject.CALCULUS).difficulty(Difficulty.EASY).type(ProblemType.MULTIPLE_CHOICE)
                .choice1("1/2").choice2("1/3").choice3("1/4").choice4("1").answer("2")
                .explanation("junit 해설").build());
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

    // 문제풀이 화면에서 답을 제출한다 (실제 사용 흐름과 동일)
    private String submit(String answer) throws Exception {
        return mockMvc.perform(post("/problems/" + problem.getId() + "/solve").with(csrf()).session(session).param("answer", answer))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
    }

    private WrongAnswer findWrongAnswer() {
        em.flush();
        em.clear();
        return wrongAnswerRepository.findByUserIdAndProblemId(student.getId(), problem.getId()).orElseThrow();
    }

    // ===== 목록 =====

    @Test
    @DisplayName("로그인하지 않으면 오답노트에 접근할 수 없다")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/wrong-answers"))
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("문제를 틀리면 오답노트의 '복습할 문제' 목록에 나타난다")
    @SuppressWarnings("unchecked")
    void wrongSubmissionAppearsInList() throws Exception {
        submit("1"); // 오답

        MvcResult result = mockMvc.perform(get("/wrong-answers").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("wrong-answer/list"))
                .andExpect(model().attribute("notReviewedCount", 1L))
                .andExpect(content().string(containsString("junit 오답노트 화면 문제")))
                .andReturn();

        List<WrongAnswer> list = (List<WrongAnswer>) result.getModelAndView().getModel().get("wrongAnswers");
        assertThat(list).hasSize(1);
        assertThat(list.get(0).getWrongCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("다시 풀어서 맞히면 '복습할 문제'에서 빠지고 '전체'에서 복습 완료로 보인다")
    @SuppressWarnings("unchecked")
    void correctAfterWrongIsReviewed() throws Exception {
        submit("1"); // 오답
        submit("2"); // 정답

        MvcResult notReviewed = mockMvc.perform(get("/wrong-answers").session(session)).andReturn();
        MvcResult all = mockMvc.perform(get("/wrong-answers").param("all", "true").session(session)).andReturn();

        assertThat((List<WrongAnswer>) notReviewed.getModelAndView().getModel().get("wrongAnswers")).isEmpty();
        List<WrongAnswer> allList = (List<WrongAnswer>) all.getModelAndView().getModel().get("wrongAnswers");
        assertThat(allList).hasSize(1);
        assertThat(allList.get(0).isReviewed()).isTrue();
    }

    @Test
    @DisplayName("오답이면 풀이 결과 화면에 오답노트 안내와 링크가 나온다")
    void resultPageLinksToWrongAnswer() throws Exception {
        String resultUrl = submit("1");
        Long wrongAnswerId = findWrongAnswer().getId();

        mockMvc.perform(get(resultUrl).session(session))
                .andExpect(content().string(containsString("이 문제는 오답노트에 있습니다")))
                .andExpect(content().string(containsString("href=\"/wrong-answers/" + wrongAnswerId + "\"")));
    }

    // ===== 상세 =====

    @Test
    @DisplayName("상세 화면에는 문제, 풀이 기록, 접힌 정답/해설, 메모가 나온다. 다른 회원은 볼 수 없다 (404)")
    void detail() throws Exception {
        submit("1");
        Long id = findWrongAnswer().getId();

        mockMvc.perform(get("/wrong-answers/" + id).session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("wrong-answer/detail"))
                .andExpect(content().string(containsString("junit 오답노트 화면 문제")))
                .andExpect(content().string(containsString("정답과 해설 보기")))
                .andExpect(content().string(containsString("junit 해설")))
                .andExpect(model().attributeExists("memoForm", "attempts"));

        User other = userRepository.save(createUser("junit_note_web02"));
        mockMvc.perform(get("/wrong-answers/" + id).session(loginSession(other)))
                .andExpect(status().isNotFound());
    }

    // ===== 메모 / 복습 완료 =====

    @Test
    @DisplayName("메모를 저장하면 상세 화면으로 돌아오고 메모가 저장된다")
    void saveMemo() throws Exception {
        submit("1");
        Long id = findWrongAnswer().getId();

        mockMvc.perform(post("/wrong-answers/" + id + "/memo").with(csrf()).session(session).param("memo", "1/3 과 1/2 를 헷갈림"))
                .andExpect(redirectedUrl("/wrong-answers/" + id))
                .andExpect(flash().attribute("successMessage", "메모를 저장했습니다."));

        assertThat(findWrongAnswer().getMemo()).isEqualTo("1/3 과 1/2 를 헷갈림");
    }

    @Test
    @DisplayName("메모가 1000자를 넘으면 저장되지 않고 오류가 표시된다")
    void saveTooLongMemo() throws Exception {
        submit("1");
        Long id = findWrongAnswer().getId();

        mockMvc.perform(post("/wrong-answers/" + id + "/memo").with(csrf()).session(session).param("memo", "가".repeat(1001)))
                .andExpect(status().isOk())
                .andExpect(view().name("wrong-answer/detail"))
                .andExpect(model().attributeHasFieldErrors("memoForm", "memo"));

        assertThat(findWrongAnswer().getMemo()).isNull();
    }

    @Test
    @DisplayName("복습 완료 버튼을 누르면 복습 완료로 표시된다")
    void markAsReviewed() throws Exception {
        submit("1");
        Long id = findWrongAnswer().getId();

        mockMvc.perform(post("/wrong-answers/" + id + "/review").with(csrf()).session(session))
                .andExpect(redirectedUrl("/wrong-answers/" + id))
                .andExpect(flash().attribute("successMessage", "복습 완료로 표시했습니다."));

        assertThat(findWrongAnswer().isReviewed()).isTrue();
    }
}
