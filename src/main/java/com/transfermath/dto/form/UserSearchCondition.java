package com.transfermath.dto.form;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.util.UriComponentsBuilder;

import com.transfermath.entity.enums.UserRole;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

/**
 * 관리자 회원 목록의 검색 조건 (/admin/users?q=kim&role=STUDENT&activity=INACTIVE&sort=NAME&size=20).
 * 회원이 많아져도 원하는 회원을 찾을 수 있도록 검색어, 권한, 접속 상태로 거르고 정렬·한 페이지 개수를 고른다.
 *
 * 주소에 잘못된 값이 들어오면(예: role=XYZ, size=7) 그 조건은 무시하고 기본값을 쓴다.
 */
@Getter
@Setter
public class UserSearchCondition {

    // 한 페이지 개수로 고를 수 있는 값
    public static final List<Integer> PAGE_SIZES = List.of(10, 20, 50);
    public static final int DEFAULT_PAGE_SIZE = 10;

    // 접속 상태 기준 일수
    public static final int RECENT_DAYS = 7;
    public static final int INACTIVE_DAYS = 30;

    private String q;            // 아이디·이름·이메일 검색어
    private UserRole role;       // 권한 (비어 있으면 전체)
    private Activity activity;   // 접속 상태 (비어 있으면 전체)
    private SortOrder sort;      // 정렬 (비어 있으면 최근 가입 순)
    private Integer size;        // 한 페이지 개수

    /** 접속 상태 */
    @Getter
    @RequiredArgsConstructor
    public enum Activity {
        RECENT("최근 " + RECENT_DAYS + "일 안에 접속"),
        INACTIVE(INACTIVE_DAYS + "일 넘게 접속 안 함");

        private final String label;
    }

    /** 정렬 */
    @Getter
    @RequiredArgsConstructor
    public enum SortOrder {
        NEWEST("최근 가입 순"),
        OLDEST("오래된 가입 순"),
        NAME("이름 순"),
        LAST_LOGIN("최근 접속 순");

        private final String label;
    }

    // 앞뒤 공백을 지운 검색어 (비어 있으면 null)
    public String getKeyword() {
        return (q == null || q.isBlank()) ? null : q.trim();
    }

    // 한 페이지 개수 (고를 수 있는 값이 아니면 기본 10개)
    public int getPageSize() {
        return (size != null && PAGE_SIZES.contains(size)) ? size : DEFAULT_PAGE_SIZE;
    }

    public SortOrder getSortOrder() {
        return (sort != null) ? sort : SortOrder.NEWEST;
    }

    // 검색어·권한·접속 상태 중 하나라도 골랐는지 (화면의 "검색 결과" / "전체" 표시)
    public boolean isFiltered() {
        return getKeyword() != null || role != null || activity != null;
    }

    /** 같은 조건으로 page 번째(0부터) 페이지를 보는 주소. 기본값인 조건은 주소에 넣지 않는다 */
    public String link(int page) {
        return build("/admin/users", page);
    }

    /** 같은 조건의 회원 전체를 CSV 파일로 내려받는 주소 */
    public String exportLink() {
        return build("/admin/users/export", 0);
    }

    private String build(String path, int page) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromPath(path);
        Map<String, Object> values = new HashMap<>();
        if (getKeyword() != null) {
            // 검색어는 {q} 자리에 나중에 넣는다. 이렇게 해야 + { } 같은 기호까지 %2B %7B 처럼 바뀐다.
            // (queryParam 에 바로 넣으면 + 가 그대로 남아서 서버가 공백으로 읽는다: kim+test → "kim test")
            uri.queryParam("q", "{q}");
            values.put("q", getKeyword());
        }
        if (role != null) {
            uri.queryParam("role", role.name());
        }
        if (activity != null) {
            uri.queryParam("activity", activity.name());
        }
        if (getSortOrder() != SortOrder.NEWEST) {
            uri.queryParam("sort", getSortOrder().name());
        }
        if (getPageSize() != DEFAULT_PAGE_SIZE) {
            uri.queryParam("size", getPageSize());
        }
        if (page > 0) {
            uri.queryParam("page", page);
        }
        // 한글 검색어는 %EA%B9%80 처럼 바꿔서 주소에 넣는다
        return uri.encode().buildAndExpand(values).toUriString();
    }
}
