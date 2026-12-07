package com.transfermath.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 서버가 시작될 때 Oracle DB 연결을 한 번 확인하는 클래스.
 *
 * Hibernate는 DB 연결에 실패해도 경고만 남기고 시작되기 때문에,
 * 여기서 JPA(EntityManager)로 SELECT 1 FROM DUAL 을 직접 실행해서 확인한다.
 * 연결에 실패하면 서버가 시작되지 않고,
 * OracleConnectionFailureAnalyzer 가 원인과 해결 방법을 출력한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DatabaseConnectionChecker implements ApplicationRunner {

    private final EntityManager entityManager;

    @Override
    public void run(ApplicationArguments args) {
        entityManager.createNativeQuery("SELECT 1 FROM DUAL").getSingleResult();
        log.info("Oracle DB 연결 확인 완료 (SELECT 1 FROM DUAL)");
    }
}
