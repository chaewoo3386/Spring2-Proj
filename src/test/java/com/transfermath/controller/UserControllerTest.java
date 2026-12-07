package com.transfermath.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;

import com.transfermath.repository.UserRepository;

/**
 * 회원가입 화면/요청 테스트.
 *
 * MockMvc 로 브라우저에서 폼을 전송하는 것과 같은 요청을 보내고 결과(화면, redirect, 오류)를 확인한다.
 * 실제 Oracle DB를 사용하며, @Transactional 로 테스트가 끝나면 자동으로 롤백된다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    // 회원가입 폼 전송 요청 (각 테스트에서 필요한 값만 바꿔서 사용)
    private MockHttpServletRequestBuilder signupPost(String loginId, String password, String passwordConfirm,
                                                     String name, String email) {
        return post("/signup").with(csrf())
                .param("loginId", loginId)
                .param("password", password)
                .param("passwordConfirm", passwordConfirm)
                .param("name", name)
                .param("email", email);
    }

    @Test
    @DisplayName("GET /signup 은 회원가입 화면을 보여준다")
    void signupForm() throws Exception {
        mockMvc.perform(get("/signup"))
                .andExpect(status().isOk())
                .andExpect(view().name("user/signup"))
                .andExpect(model().attributeExists("signupRequest"));
    }

    @Test
    @DisplayName("올바른 값으로 가입하면 저장 후 로그인 화면으로 redirect 되고 완료 메시지가 전달된다")
    void signupSuccess() throws Exception {
        mockMvc.perform(signupPost("junit_web01", "password123", "password123", "테스트학생", "junit_web01@test.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"))
                .andExpect(flash().attribute("successMessage", "회원가입이 완료되었습니다. 로그인해 주세요."));

        assertThat(userRepository.findByLoginId("junit_web01")).isPresent();
    }

    @Test
    @DisplayName("빈 값으로 가입하면 가입 화면으로 돌아오고, 모든 입력칸에 오류가 1개씩 표시된다")
    void signupWithBlankValues() throws Exception {
        MvcResult result = mockMvc.perform(signupPost("", "", "", "", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("user/signup"))
                .andExpect(model().attributeHasFieldErrors("signupRequest",
                        "loginId", "password", "passwordConfirm", "name", "email"))
                .andReturn();

        // 한 입력칸에 오류 메시지가 여러 개 표시되지 않는지 확인
        BindingResult bindingResult = (BindingResult) result.getModelAndView().getModel()
                .get(BindingResult.MODEL_KEY_PREFIX + "signupRequest");
        for (String field : new String[] {"loginId", "password", "passwordConfirm", "name", "email"}) {
            assertThat(bindingResult.getFieldErrorCount(field)).as(field + " 오류 개수").isEqualTo(1);
        }
    }

    @Test
    @DisplayName("형식이 맞지 않는 아이디/비밀번호/이메일은 오류가 표시된다")
    void signupWithInvalidFormat() throws Exception {
        mockMvc.perform(signupPost("ab", "12345678", "12345678", "테스트학생", "not-an-email"))
                .andExpect(status().isOk())
                .andExpect(view().name("user/signup"))
                .andExpect(model().attributeHasFieldErrors("signupRequest", "loginId", "password", "email"));

        assertThat(userRepository.findByLoginId("ab")).isEmpty();
    }

    @Test
    @DisplayName("비밀번호와 비밀번호 확인이 다르면 오류가 표시된다")
    void signupWithPasswordMismatch() throws Exception {
        mockMvc.perform(signupPost("junit_web01", "password123", "password999", "테스트학생", "junit_web01@test.com"))
                .andExpect(status().isOk())
                .andExpect(view().name("user/signup"))
                .andExpect(model().attributeHasFieldErrorCode("signupRequest", "passwordConfirm", "mismatch"));

        assertThat(userRepository.findByLoginId("junit_web01")).isEmpty();
    }

    @Test
    @DisplayName("이미 사용 중인 아이디로 가입하면 아이디 입력칸에 중복 오류가 표시된다")
    void signupWithDuplicateLoginId() throws Exception {
        mockMvc.perform(signupPost("junit_web01", "password123", "password123", "테스트학생", "junit_web01@test.com"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(signupPost("junit_web01", "password123", "password123", "다른학생", "junit_web02@test.com"))
                .andExpect(status().isOk())
                .andExpect(view().name("user/signup"))
                .andExpect(model().attributeHasFieldErrorCode("signupRequest", "loginId", "duplicate"));
    }
}
