package com.transfermath.controller;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * 메인 화면과 로그인 유지 요청.
 */
@Controller
public class HomeController {

    // GET / → templates/index.html 화면을 보여준다
    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("message", "Transfer Math Server is running.");
        return "index";
    }

    // 로그인 유지 (응답 내용 없음, 204 No Content)
    // 세션은 30분 동안 요청이 없으면 만료된다. 모의고사 시험 화면은 제출할 때까지 서버에 요청을 보내지 않으므로,
    // 시험 화면의 스크립트가 몇 분마다 이 주소를 호출해서 시험 중에 로그아웃되지 않게 한다.
    @GetMapping("/keep-alive")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void keepAlive() {
    }
}
