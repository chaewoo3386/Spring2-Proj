import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 예시 데이터(회원, 문제, 모의고사) 입력 프로그램.
 *
 * 실행 중인 서버에 회원가입 화면, 관리자 화면의 폼과 똑같은 요청을 보내서 데이터를 등록한다.
 * DB 에 직접 INSERT 하지 않으므로, 화면에서 직접 입력할 때와 같은 검증(필수 항목, 정답 번호 등)을 거쳐 저장된다.
 *
 * 실행 방법은 seed/README.md 참고. (프로젝트 폴더에서 실행)
 *   java -Dfile.encoding=UTF-8 seed/SeedData.java members
 *   java -Dfile.encoding=UTF-8 seed/SeedData.java problems
 *   java -Dfile.encoding=UTF-8 seed/SeedData.java mock-tests
 */
public class SeedData {

    private static final String BASE_URL = "http://localhost:8080";
    private static final Path SEED_DIR = Path.of("seed");
    private static final String SOURCE = "자체 제작 예시 문제"; // 문제의 출처 칸에 넣을 값

    // 쿠키(로그인 세션)를 기억하는 HTTP 클라이언트.
    // 등록 성공 여부를 redirect 주소로 확인하기 위해 redirect 는 따라가지 않는다
    private static final HttpClient client = HttpClient.newBuilder()
            .cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    record Account(String role, String loginId, String password, String name, String email) {
    }

    // 데이터 파일의 블록 하나 (=== 이름 + 항목들)
    record Block(String name, Map<String, String> fields) {
    }

    public static void main(String[] args) throws Exception {
        String command = (args.length > 0) ? args[0] : "";
        switch (command) {
            case "members" -> signupMembers();
            case "problems" -> createProblems();
            case "mock-tests" -> createMockTests();
            default -> System.out.println("사용법: java -Dfile.encoding=UTF-8 seed/SeedData.java [members | problems | mock-tests]");
        }
    }

    // ===== 1. 회원가입 (accounts.txt) =====

    static void signupMembers() throws Exception {
        for (Account account : readAccounts()) {
            Map<String, String> form = new LinkedHashMap<>();
            form.put("_csrf", csrfToken(get("/signup").body()));
            form.put("loginId", account.loginId());
            form.put("password", account.password());
            form.put("passwordConfirm", account.password());
            form.put("name", account.name());
            form.put("email", account.email());

            HttpResponse<String> response = post("/signup", form);
            if (response.statusCode() == 302) {
                System.out.println("가입 완료: " + account.loginId() + " (" + account.name() + ")");
            } else {
                // 이미 가입한 아이디/이메일이면 가입 화면이 오류 메시지와 함께 다시 나온다
                System.out.println("가입하지 않음: " + account.loginId() + " " + errorMessages(response.body()));
            }
        }

        Account admin = findAdmin();
        System.out.println();
        System.out.println("관리자 권한은 화면에서 줄 수 없으므로 SQL Developer 에서 아래 SQL 을 실행하세요.");
        System.out.println("  UPDATE USERS SET ROLE = 'ADMIN' WHERE LOGIN_ID = '" + admin.loginId() + "';");
        System.out.println("  COMMIT;");
    }

    // ===== 2. 문제 등록 (problems 폴더의 *.txt) =====

    static void createProblems() throws Exception {
        loginAsAdmin();
        List<String> existingTitles = new ArrayList<>(problemIdsByTitle().keySet());
        String csrf = csrfToken(get("/admin/problems/new").body());

        int created = 0;
        int skipped = 0;
        for (Block problem : readProblems()) {
            Map<String, String> p = problem.fields();
            if (existingTitles.contains(p.get("제목"))) {
                skipped++; // 같은 제목의 문제가 이미 있으면 다시 등록하지 않는다
                continue;
            }

            // 관리자 문제 등록 화면(admin/problem/form.html)의 입력 칸 이름과 같다
            Map<String, String> form = new LinkedHashMap<>();
            form.put("_csrf", csrf);
            form.put("title", p.get("제목"));
            form.put("subject", p.get("과목"));
            form.put("difficulty", p.get("난이도"));
            form.put("type", p.getOrDefault("유형", "MULTIPLE_CHOICE")); // "유형:" 줄이 없으면 객관식
            form.put("content", p.get("문제"));
            for (int i = 1; i <= 5; i++) { // 주관식은 보기가 없으므로 빈 칸으로 보낸다 (저장하지 않음)
                form.put("choice" + i, p.getOrDefault("보기" + i, ""));
            }
            form.put("answer", p.get("정답"));
            form.put("explanation", p.getOrDefault("해설", ""));
            form.put("source", SOURCE);

            HttpResponse<String> response = post("/admin/problems", form);
            // 등록에 성공하면 문제 상세 화면(/admin/problems/{id})으로 redirect 된다
            if (!location(response).matches(".*/admin/problems/\\d+")) {
                System.out.println("등록 실패: " + problem.name() + " " + errorMessages(response.body()));
                System.exit(1);
            }
            created++;
            System.out.println("등록: " + problem.name() + " " + p.get("제목"));
        }
        System.out.println("문제 등록 " + created + "개, 이미 있어서 건너뜀 " + skipped + "개");
    }

    // ===== 3. 모의고사 등록 (mock-tests.txt) =====

    static void createMockTests() throws Exception {
        loginAsAdmin();

        // 문제 코드(CAL-01) → 제목 → 서버의 문제 번호(ID)
        Map<String, String> titleByCode = new LinkedHashMap<>();
        for (Block problem : readProblems()) {
            titleByCode.put(problem.name(), problem.fields().get("제목"));
        }
        Map<String, Long> idByTitle = problemIdsByTitle();
        String existingList = get("/admin/mock-tests").body();
        String csrf = csrfToken(get("/admin/mock-tests/new").body());

        for (Block mockTest : readBlocks(SEED_DIR.resolve("mock-tests.txt"))) {
            String title = mockTest.name();
            if (existingList.contains(">" + escapeHtml(title) + "</a>")) {
                System.out.println("이미 있어서 건너뜀: " + title);
                continue;
            }

            // 관리자 모의고사 등록 화면의 입력 칸: numbers[문제ID] = 문항 번호, points[문제ID] = 배점
            Map<String, String> form = new LinkedHashMap<>();
            form.put("_csrf", csrf);
            form.put("title", title);
            form.put("description", mockTest.fields().get("설명"));
            form.put("timeLimitMinutes", mockTest.fields().get("제한시간"));

            Matcher item = Pattern.compile("([A-Z]+-\\d+)\\s*:\\s*(\\d+)").matcher(mockTest.fields().get("문항"));
            int number = 0;
            int totalPoints = 0;
            while (item.find()) {
                String code = item.group(1);
                Long problemId = idByTitle.get(titleByCode.get(code));
                if (problemId == null) {
                    System.out.println("등록 실패: " + code + " 문제가 서버에 없습니다. problems 를 먼저 실행하세요.");
                    System.exit(1);
                }
                number++;
                totalPoints += Integer.parseInt(item.group(2));
                form.put("numbers[" + problemId + "]", String.valueOf(number));
                form.put("points[" + problemId + "]", item.group(2));
            }

            HttpResponse<String> response = post("/admin/mock-tests", form);
            if (!location(response).matches(".*/admin/mock-tests/\\d+")) {
                System.out.println("등록 실패: " + title + " " + errorMessages(response.body()));
                System.exit(1);
            }
            System.out.println("등록: " + title + " (" + number + "문항, " + totalPoints + "점)");
        }
    }

    // ===== 로그인 =====

    static Account findAdmin() throws IOException {
        return readAccounts().stream()
                .filter(account -> account.role().equals("ADMIN"))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("accounts.txt 에 ADMIN 계정이 없습니다."));
    }

    // 관리자 계정으로 로그인하고, 관리자 페이지에 들어갈 수 있는지 확인한다
    static void loginAsAdmin() throws Exception {
        Account admin = findAdmin();
        Map<String, String> form = new LinkedHashMap<>();
        form.put("_csrf", csrfToken(get("/login").body()));
        form.put("loginId", admin.loginId());
        form.put("password", admin.password());

        // 로그인에 실패하면 /login?error 로 redirect 된다
        if (location(post("/login", form)).contains("/login")) {
            System.out.println("로그인 실패: " + admin.loginId() + " (먼저 members 를 실행하세요)");
            System.exit(1);
        }
        if (get("/admin").statusCode() != 200) {
            System.out.println(admin.loginId() + " 계정에 관리자 권한이 없습니다. (members 실행 후 안내된 SQL 을 실행하세요)");
            System.exit(1);
        }
    }

    // 서버에 등록된 문제의 제목 → 문제 번호(ID). 모의고사 등록 화면의 문제 목록에서 읽는다
    static Map<String, Long> problemIdsByTitle() throws Exception {
        String html = get("/admin/mock-tests/new").body();
        Matcher row = Pattern.compile("name=\"numbers\\[(\\d+)]\"[\\s\\S]*?target=\"_blank\"[^>]*>([^<]*)</a>").matcher(html);
        Map<String, Long> ids = new LinkedHashMap<>();
        while (row.find()) {
            ids.put(unescapeHtml(row.group(2).trim()), Long.valueOf(row.group(1)));
        }
        return ids;
    }

    // ===== HTTP 요청 =====

    static HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE_URL + path)).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    // 화면의 <form method="post"> 와 같은 형식(application/x-www-form-urlencoded)으로 보낸다
    static HttpResponse<String> post(String path, Map<String, String> params) throws IOException, InterruptedException {
        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, String> param : params.entrySet()) {
            if (body.length() > 0) {
                body.append('&');
            }
            body.append(URLEncoder.encode(param.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(param.getValue(), StandardCharsets.UTF_8));
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE_URL + path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    static String location(HttpResponse<String> response) {
        return response.headers().firstValue("Location").orElse("");
    }

    // 폼에 숨은 입력 칸으로 들어 있는 CSRF 토큰 (Spring Security 는 이 값이 없는 POST 요청을 거부한다)
    static String csrfToken(String html) {
        Matcher matcher = Pattern.compile("<input[^>]*name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        if (!matcher.find()) {
            throw new IllegalStateException("CSRF 토큰을 찾지 못했습니다. 서버가 실행 중인지 확인하세요.");
        }
        return matcher.group(1);
    }

    // 화면에 표시된 오류 메시지 (class="error" 등)
    static List<String> errorMessages(String html) {
        Matcher matcher = Pattern.compile("class=\"(?:error|alert-error)[^\"]*\"[^>]*>([^<]+)<").matcher(html);
        List<String> messages = new ArrayList<>();
        while (matcher.find()) {
            messages.add(unescapeHtml(matcher.group(1).trim()));
        }
        return messages;
    }

    static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    static String unescapeHtml(String text) {
        return text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&amp;", "&");
    }

    // ===== 데이터 파일 읽기 =====

    static List<Account> readAccounts() throws IOException {
        List<Account> accounts = new ArrayList<>();
        for (String line : Files.readAllLines(SEED_DIR.resolve("accounts.txt"), StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\|");
            accounts.add(new Account(parts[0].trim(), parts[1].trim(), parts[2].trim(), parts[3].trim(), parts[4].trim()));
        }
        return accounts;
    }

    // problems 폴더의 모든 .txt 파일 (파일 이름 순)
    static List<Block> readProblems() throws IOException {
        List<Path> files;
        try (Stream<Path> list = Files.list(SEED_DIR.resolve("problems"))) {
            files = list.filter(path -> path.toString().endsWith(".txt")).sorted().toList();
        }
        List<Block> problems = new ArrayList<>();
        for (Path file : files) {
            problems.addAll(readBlocks(file));
        }
        return problems;
    }

    /**
     * "=== 이름" 으로 시작하는 블록들을 읽는다.
     * 블록 안의 "항목: 값" 줄이 새 항목을 시작하고, 그 아래의 줄들은 다음 항목이 나올 때까지 같은 항목의 값(여러 줄)이 된다.
     * # 으로 시작하는 줄은 주석이다.
     */
    static List<Block> readBlocks(Path file) throws IOException {
        Pattern fieldLine = Pattern.compile("^(유형|과목|난이도|제목|문제|보기[1-5]|정답|해설|제한시간|설명|문항):\\s?(.*)$");
        List<Block> blocks = new ArrayList<>();
        Map<String, StringBuilder> fields = null;
        String name = null;
        StringBuilder current = null;

        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("=== ")) {
                if (name != null) {
                    blocks.add(toBlock(name, fields));
                }
                name = line.substring(4).trim();
                fields = new LinkedHashMap<>();
                current = null;
                continue;
            }
            Matcher matcher = fieldLine.matcher(line);
            if (fields != null && matcher.matches()) {
                current = new StringBuilder(matcher.group(2));
                fields.put(matcher.group(1), current);
            } else if (current != null) {
                current.append('\n').append(line);
            }
        }
        if (name != null) {
            blocks.add(toBlock(name, fields));
        }
        return blocks;
    }

    private static Block toBlock(String name, Map<String, StringBuilder> fields) {
        Map<String, String> values = new LinkedHashMap<>();
        fields.forEach((key, value) -> values.put(key, value.toString().strip()));
        return new Block(name, values);
    }
}
