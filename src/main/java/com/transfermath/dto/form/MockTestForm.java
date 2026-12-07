package com.transfermath.dto.form;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 관리자 모의고사 등록 폼에서 입력받는 값.
 *
 * 등록 화면에는 전체 문제 목록이 나오고, 문제마다 "문항 번호"와 "배점" 칸이 있다.
 * 문항 번호를 입력한 문제만 출제된다. (비워 두면 출제하지 않음)
 * 화면의 입력 칸 이름은 numbers[문제ID], points[문제ID] 이고, Spring 이 아래 Map 에 담아 준다.
 *   예) numbers[12]=1, points[12]=5 → 12번 문제를 1번 문항으로, 5점
 *
 * "문항 번호는 1번부터 빠짐없이" 같은 규칙은 MockTestAdminController 에서 검증한다.
 */
@Getter
@Setter
@NoArgsConstructor
public class MockTestForm {

    @NotBlank(message = "제목을 입력해 주세요.")
    @Size(max = 200, message = "제목은 200자 이하로 입력해 주세요.")
    private String title;

    @Size(max = 1000, message = "설명은 1000자 이하로 입력해 주세요.")
    private String description;

    @NotNull(message = "제한 시간을 입력해 주세요.")
    @Min(value = 1, message = "제한 시간은 1~300분 사이로 입력해 주세요.")
    @Max(value = 300, message = "제한 시간은 1~300분 사이로 입력해 주세요.")
    private Integer timeLimitMinutes;

    // key: 문제 ID, value: 문항 번호 (비워 둔 문제는 null)
    private Map<Long, Integer> numbers = new HashMap<>();

    // key: 문제 ID, value: 배점
    private Map<Long, Integer> points = new HashMap<>();

    // 출제할 문제의 ID (문항 번호 순)
    public List<Long> getSelectedProblemIds() {
        return numbers.entrySet().stream()
                .filter(entry -> entry.getValue() != null)
                .sorted(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .toList();
    }
}
