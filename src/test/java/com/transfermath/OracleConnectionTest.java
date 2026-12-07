package com.transfermath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.sql.Connection;
import java.sql.DatabaseMetaData;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import lombok.extern.slf4j.Slf4j;

/**
 * Oracle DB 연결 확인 테스트.
 *
 * 실제 Oracle DB(application.properties + db-secret.properties 설정)에 접속한다.
 * DB에 연결하지 못하면 시작 시점의 연결 확인(config/DatabaseConnectionChecker)에서 실패해
 * Spring Boot가 시작되지 않으므로 모든 테스트가 실패하며,
 * 콘솔의 "APPLICATION FAILED TO START" 아래에 ORA 오류 코드와 해결 방법이 출력된다.
 * (config/OracleConnectionFailureAnalyzer 참고)
 */
@Slf4j
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OracleConnectionTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private DataSource dataSource;

    @Test
    @Order(1)
    @DisplayName("1. Spring Boot Application Context가 정상적으로 실행된다")
    void contextLoads() {
        assertThat(applicationContext)
                .as("ApplicationContext가 생성되지 않았습니다.")
                .isNotNull();
    }

    @Test
    @Order(2)
    @DisplayName("2. JPA(EntityManagerFactory)가 정상적으로 초기화된다")
    void jpaInitialized() {
        assertThat(entityManagerFactory.isOpen())
                .as("EntityManagerFactory가 열려 있지 않습니다. JPA 초기화에 실패했습니다.")
                .isTrue();
        assertThat(entityManager)
                .as("EntityManager를 주입받지 못했습니다.")
                .isNotNull();
    }

    @Test
    @Order(3)
    @DisplayName("3. Oracle JDBC Driver가 정상적으로 로딩된다")
    void oracleDriverLoaded() throws Exception {
        assertThatCode(() -> Class.forName("oracle.jdbc.OracleDriver"))
                .as("oracle.jdbc.OracleDriver 클래스를 찾을 수 없습니다. pom.xml의 ojdbc11 의존성을 확인하세요.")
                .doesNotThrowAnyException();

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            log.info("JDBC Driver : {} {}", metaData.getDriverName(), metaData.getDriverVersion());

            assertThat(metaData.getDriverName())
                    .as("Oracle이 아닌 다른 JDBC Driver가 사용되고 있습니다.")
                    .containsIgnoringCase("Oracle");
        }
    }

    @Test
    @Order(4)
    @DisplayName("4. Oracle DB에 실제로 연결된다")
    void connectToOracle() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            log.info("DB 제품    : {}", metaData.getDatabaseProductVersion().lines().findFirst().orElse(""));
            log.info("접속 URL   : {}", metaData.getURL());
            log.info("접속 계정  : {}", metaData.getUserName());

            assertThat(connection.isValid(3))
                    .as("Oracle DB 연결이 유효하지 않습니다.")
                    .isTrue();
            assertThat(metaData.getDatabaseProductName())
                    .as("연결된 DB가 Oracle이 아닙니다.")
                    .isEqualTo("Oracle");
        }
    }

    @Test
    @Order(5)
    @DisplayName("5. JPA로 SELECT 1 FROM DUAL 을 실행할 수 있다")
    void selectOneFromDual() {
        Object result = entityManager.createNativeQuery("SELECT 1 FROM DUAL").getSingleResult();
        log.info("SELECT 1 FROM DUAL 결과 : {}", result);

        assertThat(((Number) result).intValue())
                .as("SELECT 1 FROM DUAL 의 결과가 1이 아닙니다.")
                .isEqualTo(1);
    }
}
