package com.transfermath;

import java.io.IOException;
import java.util.Set;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.context.ConfigurableApplicationContext;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.SessionTrackingMode;
import lombok.extern.slf4j.Slf4j;

/**
 * 편입수학 문제풀이 및 출석관리 서비스의 시작점.
 * 이 클래스가 있는 com.transfermath 패키지와 그 하위 패키지를 자동으로 스캔한다.
 *
 * 실행 방법
 *  1. Eclipse 의 Tomcat 11 서버에 올려서 실행 (Run As → Run on Server) : Tomcat 이 onStartup 을 호출해서 시작한다
 *  2. main 메서드 실행 (Run As → Java Application, mvnw spring-boot:run) : 프로젝트 안의 내장 Tomcat 으로 실행하고,
 *     서버가 다 뜨면 기본 브라우저로 메인 화면을 연다
 */
@Slf4j
@SpringBootApplication
public class TransferMathApplication extends SpringBootServletInitializer {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(TransferMathApplication.class, args);
        openBrowser("http://localhost:" + context.getEnvironment().getProperty("local.server.port"));
    }

    // 윈도우 PC 에서만 기본 브라우저를 연다. main 에서만 호출하므로 Tomcat 서버에 올렸을 때나 테스트에서는 열리지 않는다
    // 브라우저를 열지 못해도 서버는 계속 실행되므로, 안내만 남기고 넘어간다
    private static void openBrowser(String url) {
        if (!System.getProperty("os.name").startsWith("Windows")) {
            return;
        }
        try {
            new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
        } catch (IOException e) {
            log.warn("브라우저를 열지 못했습니다. 직접 접속하세요: {}", url, e);
        }
    }

    // Tomcat 서버에 올렸을 때는 application.properties 의 server.servlet.session.* 설정이 적용되지 않으므로
    // 같은 값을 여기서 직접 설정한다
    @Override
    public void onStartup(ServletContext servletContext) throws ServletException {
        servletContext.setSessionTimeout(30);                                       // 30분
        servletContext.setSessionTrackingModes(Set.of(SessionTrackingMode.COOKIE)); // 세션 ID 는 쿠키로만
        servletContext.getSessionCookieConfig().setAttribute("SameSite", "Lax");    // 다른 사이트의 POST 에는 쿠키 안 보냄
        super.onStartup(servletContext);
    }
}
