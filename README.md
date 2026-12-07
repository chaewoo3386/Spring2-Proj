# Transfer Math

편입수학 문제풀이 및 출석관리 웹 서비스 (개인 프로젝트)

편입수학 4과목(미적분, 다변수 미적분, 선형대수, 공학수학) 문제를 풀고, 틀린 문제를 오답노트로 복습하고,
모의고사와 출석으로 학습을 관리하는 웹 서비스입니다. 관리자는 회원·문제·모의고사·오류 신고를 관리합니다.

요구사항 정의서, 설계도, 일정표, 테스트 결과 보고서, 발표 자료, 시연 영상, 프로젝트 보고서는 [docs](docs/README.md) 폴더에 있습니다.

## 주요 기능

| 구분 | 기능 |
|---|---|
| 학생 | 문제 풀기 (과목 탭, 객관식·주관식 자동 채점, 값이 같은 수식은 정답 처리) |
| | 해설 모음, 오답노트 (과목별 보기, 메모, 다시 풀기, 복습 완료) |
| | 모의고사 (서버 기준 타이머, 시간 종료 시 자동 제출, 답 자동 저장, 시험 화면 이탈 기록·3회 자동 제출, 복사·인쇄·화면 캡처 제한) |
| | 출석체크 (달력, 연속 출석), 주간 리포트 (한 주 학습 기록을 지난주와 비교) |
| | 문제 오류 신고, 내 정보 (내 오류 신고 내역, 회원 탈퇴) |
| 관리자 | 대시보드, 회원 관리 (검색·필터·정렬·CSV, 회원 상세의 학습 현황·주간 리포트, 권한 변경) |
| | 문제 관리, 모의고사 관리 (응시 결과·이탈 횟수), 날짜별 출석 현황, 오류 신고 처리 |

권한: 학습 화면은 학생만, 관리자 페이지(`/admin/**`)는 관리자만 들어갈 수 있습니다. (그 밖에는 403 화면)

## 사용 기술

- Java 17, Spring Boot 3.5 (Spring MVC, Spring Data JPA, Spring Security, Validation)
- Thymeleaf (+ thymeleaf-extras-springsecurity6), MathJax 3 (수식 표시, 인터넷 연결 필요)
- Oracle Database (XE 21c 에서 개발·테스트, ojdbc11)
- 빌드: Maven Wrapper (`mvnw`), 패키징: war (내장 Tomcat 또는 외부 Tomcat 11)
- 테스트: JUnit 5, AssertJ, Spring Boot Test, Spring Security Test (MockMvc)

## 폴더 구조

```
transfer-math
├─ src/main/java/com/transfermath
│   ├─ config        보안 설정(SecurityConfig), DB 연결 확인
│   ├─ controller    학생 화면 / admin: 관리자 화면
│   ├─ service       업무 로직 (grading: 채점기, admin: 관리자용)
│   ├─ repository    Spring Data JPA Repository
│   ├─ entity        JPA Entity (10개 테이블), enums: 과목·난이도 등 코드값
│   ├─ dto           화면에 넘기는 값 (form: 입력 폼)
│   └─ exception     404 등 예외
├─ src/main/resources
│   ├─ templates     Thymeleaf 화면 (fragments: 공통 조각, error: 오류 화면)
│   ├─ static/css    style.css
│   ├─ application.properties
│   └─ db-secret.properties.example   DB 계정 파일 예시
├─ src/test/java     자동화 테스트 (Controller · Service · Repository · DTO · 채점기)
├─ seed              예시 데이터 (문제 600개, 모의고사 5회분)와 등록 프로그램
└─ docs              프로젝트 문서 (요구사항 정의서, 설계도, 일정표, 테스트 결과, 발표 자료, 보고서)
```

## 설치 및 실행

### 1. 준비

- JDK 17
- Oracle Database (예: Oracle Database 21c Express Edition). 서비스 `OracleServiceXE` 와 리스너가 실행 중이어야 합니다.
- (선택) Eclipse + Tomcat 11 : 외부 Tomcat 에 올려서 실행할 때

### 2. DB 계정 만들기

SQL Developer 등에서 관리자 계정(SYSTEM)으로 접속해 이 서비스가 쓸 계정을 만듭니다.
계정 이름과 비밀번호는 원하는 값으로 정합니다.

```sql
CREATE USER 계정이름 IDENTIFIED BY 비밀번호;
GRANT CONNECT, RESOURCE TO 계정이름;
ALTER USER 계정이름 QUOTA UNLIMITED ON USERS;
```

테이블과 시퀀스는 서버를 처음 실행할 때 JPA 가 자동으로 만듭니다. (`spring.jpa.hibernate.ddl-auto=update`)

### 3. DB 접속 정보 설정

계정은 `application.properties` 에 직접 쓰지 않고 따로 파일을 만들어 넣습니다. (`.gitignore` 에 등록되어 있음)

1. `src/main/resources/db-secret.properties.example` 을 같은 폴더에 `db-secret.properties` 로 복사합니다.
2. `spring.datasource.username`, `spring.datasource.password` 를 2번에서 만든 계정으로 바꿉니다.

DB 주소는 `application.properties` 의 `spring.datasource.url` (기본 `jdbc:oracle:thin:@localhost:1521:xe`) 입니다.
다른 PC나 다른 SID 를 쓰면 이 값을 바꿉니다.

### 4. 실행

프로젝트 폴더(`transfer-math`)에서 실행합니다.

```
mvnw spring-boot:run
```

- Windows 명령 프롬프트·PowerShell 에서는 `mvnw.cmd spring-boot:run` 도 같습니다.
- 서버가 뜨면 `http://localhost:8080` 이 기본 브라우저로 열립니다. (Windows)
- 8080 포트를 이미 쓰고 있으면: `mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8081`
- Eclipse 에서는 `TransferMathApplication` 을 Java Application 으로 실행하거나, Tomcat 11 서버에 올려서(Run on Server) 실행합니다.

DB 에 연결하지 못하면 서버가 시작되지 않고, 콘솔의 `APPLICATION FAILED TO START` 아래에 원인과 해결 방법이 나옵니다.

| 오류 | 확인할 것 |
|---|---|
| ORA-01017 | `db-secret.properties` 의 계정·비밀번호 |
| ORA-12541, ORA-17002 | Oracle 서비스·리스너 실행 여부, URL 의 호스트·포트 |
| ORA-12505, ORA-12514 | URL 끝의 SID/서비스 이름 (예: `:xe`) |
| ORA-28000 | 계정 잠금 해제 (`ALTER USER 계정이름 ACCOUNT UNLOCK;`) |

### 5. 예시 데이터 등록

빈 DB 에 예시 회원, 문제 600개(객관식 560개, 주관식 40개), 모의고사 5회분(각 30문항, 26~30번 주관식)을 넣으려면 서버를 실행한 상태에서 `seed` 폴더의 프로그램을 실행합니다.
순서와 명령은 [seed/README.md](seed/README.md) 에 있습니다.

1. 회원가입 (관리자 1명 + 학생 5명): `java -Dfile.encoding=UTF-8 seed/SeedData.java members`
2. SQL Developer 에서 관리자 권한 주기: `UPDATE USERS SET ROLE = 'ADMIN' WHERE LOGIN_ID = 'admin'; COMMIT;`
3. 문제 등록: `java -Dfile.encoding=UTF-8 seed/SeedData.java problems`
4. 모의고사 등록: `java -Dfile.encoding=UTF-8 seed/SeedData.java mock-tests`

예시 계정의 아이디·비밀번호는 `seed/accounts.txt` 에 있습니다.
화면에서 회원가입하면 학생 권한이 되고, 관리자 권한은 위 2번처럼 DB 에서 주거나 관리자 화면의 [권한 변경]으로 줍니다.

### 6. 테스트

```
mvnw test
```

- Repository·통합 테스트는 실제 Oracle DB 에 연결하므로 Oracle 이 실행 중이어야 합니다.
- 테스트는 트랜잭션 안에서 실행되고 끝나면 롤백되므로 DB 데이터가 바뀌지 않습니다.
  동시 요청 테스트 2개(SolveServiceConcurrencyTest, UserServiceConcurrencyTest)는 두 요청이 실제로 동시에 커밋되어야 해서 트랜잭션 없이 실행하고, 끝나면 만든 데이터를 직접 지웁니다.

## 참고

- 세션은 30분 동안 요청이 없으면 만료됩니다. 모의고사 시험 화면은 5분마다 로그인 유지 요청을 보냅니다.
- 날짜(출석, 오늘, 주간 리포트의 한 주)는 한국 시간(Asia/Seoul) 기준입니다.
- 과목 등 코드값(enum)을 추가하면 해당 컬럼의 CHECK 제약조건을 DB 에서 직접 고쳐야 합니다. (`ddl-auto=update` 는 CHECK 제약조건을 바꾸지 않음)
- 모의고사 시험 화면에서 입력한 답은 고를 때마다 자동 저장되어, 제출 전에 새로고침하거나 창을 닫았다가 이어서 풀어도 남아 있습니다.
- 웹 페이지는 다른 탭·창으로 이동하는 것과 화면 캡처를 완전히 막을 수 없습니다. 그래서 모의고사 시험 화면은 이동하는 순간 안내 창으로 문제를 가리고 이탈을 기록하며, 이탈이 3회가 되면 자동으로 제출합니다. 복사·오른쪽 버튼 메뉴·인쇄는 막고, Windows 키(Mac은 Command 키)를 누르는 동안 문제를 가리며, Print Screen 키는 이탈 1회로 기록합니다. 휴대폰 촬영은 막을 수 없습니다.
