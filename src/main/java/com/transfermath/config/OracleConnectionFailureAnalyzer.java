package com.transfermath.config;

import java.sql.SQLException;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * Oracle DB 연결 실패로 서버(또는 테스트)가 시작되지 못했을 때,
 * 긴 스택 트레이스 대신 "원인"과 "해결 방법"을 한눈에 보여주는 클래스.
 *
 * Spring Boot는 시작에 실패하면 예외 원인 중에 SQLException이 있는지 찾아
 * 이 클래스의 analyze()를 호출하고, 결과를 "APPLICATION FAILED TO START" 아래에 출력한다.
 * 등록 위치: src/main/resources/META-INF/spring.factories
 */
public class OracleConnectionFailureAnalyzer extends AbstractFailureAnalyzer<SQLException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, SQLException cause) {
        String description = "Oracle DB에 연결하지 못했습니다.\n"
                + "  오류 코드  : ORA-" + String.format("%05d", cause.getErrorCode()) + "\n"
                + "  원본 메시지: " + cause.getMessage();
        return new FailureAnalysis(description, actionFor(cause.getErrorCode()), cause);
    }

    // 자주 발생하는 Oracle 오류 코드별 해결 방법
    private String actionFor(int errorCode) {
        return switch (errorCode) {
            case 1017 -> "아이디 또는 비밀번호가 틀렸습니다.\n"
                    + "src/main/resources/db-secret.properties 의 spring.datasource.username / password 를 확인하세요.\n"
                    + "(값이 YOUR_USERNAME / YOUR_PASSWORD 그대로라면 실제 Oracle 계정으로 바꿔야 합니다)";
            case 28000 -> "Oracle 계정이 잠겨 있습니다.\n"
                    + "SQL Developer에서 관리자 계정으로 ALTER USER 계정명 ACCOUNT UNLOCK; 을 실행하세요.";
            case 28001 -> "Oracle 계정의 비밀번호가 만료되었습니다. SQL Developer에서 비밀번호를 변경하세요.";
            case 12505, 12514 -> "Oracle 리스너는 응답했지만 SID/서비스 이름이 맞지 않습니다.\n"
                    + "application.properties 의 spring.datasource.url 끝부분(예: :xe)을 확인하세요.";
            case 17002, 12541 -> "Oracle 리스너에 접속할 수 없습니다.\n"
                    + "Oracle 서비스(OracleServiceXE, ...TNSListener)가 실행 중인지,\n"
                    + "spring.datasource.url 의 호스트/포트(localhost:1521)가 맞는지 확인하세요.";
            case 1034, 27101 -> "Oracle 리스너는 응답했지만 DB 인스턴스가 시작되지 않았습니다.\n"
                    + "Windows 서비스에서 OracleServiceXE 를 시작하세요.";
            default -> "위 원본 메시지의 ORA 오류 코드를 기준으로 원인을 확인하세요.";
        };
    }
}
