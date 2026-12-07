package com.transfermath.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import jakarta.servlet.RequestDispatcher;

/**
 * 오류 화면 테스트 (templates/error.html).
 *
 * 실제 서버에서는 오류가 나면 톰캣이 /error 주소로 다시 요청을 보내 오류 화면을 그린다.
 * MockMvc 는 이 과정을 하지 않으므로, 톰캣이 넣어 주는 오류 코드를 직접 넣고 /error 를 요청한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ErrorPageTest {

    @Autowired
    private MockMvc mockMvc;

    private MockHttpServletRequestBuilder errorRequest(int statusCode) {
        return get("/error").accept(MediaType.TEXT_HTML)
                .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, statusCode)
                .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/problems/abc");
    }

    @Test
    @DisplayName("주소 형식이 잘못된 경우(400) 영어 기본 화면 대신 한글 오류 화면이 나온다")
    void badRequest() throws Exception {
        mockMvc.perform(errorRequest(400))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("error"))
                .andExpect(content().string(containsString("요청을 처리할 수 없습니다")))
                .andExpect(content().string(containsString("오류 코드 400")))
                .andExpect(content().string(not(containsString("<h1>Whitelabel Error Page</h1>"))));
    }

    @Test
    @DisplayName("오류 없이 /error 주소를 직접 열면 오류 코드(999)를 보여주지 않는다")
    void openErrorPageDirectly() throws Exception {
        mockMvc.perform(get("/error").accept(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("요청을 처리할 수 없습니다")))
                .andExpect(content().string(not(containsString("<p class=\"meta\">")))); // 오류 코드 줄
    }

    @Test
    @DisplayName("서버 오류(500)는 잠시 후 다시 시도하라는 안내가 나온다")
    void serverError() throws Exception {
        mockMvc.perform(errorRequest(500))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(containsString("일시적인 오류가 발생했습니다")))
                .andExpect(content().string(containsString("오류 코드 500")));
    }
}
