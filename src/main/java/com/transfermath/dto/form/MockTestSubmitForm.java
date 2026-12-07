package com.transfermath.dto.form;

import java.util.HashMap;
import java.util.Map;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 모의고사 시험 화면에서 제출하는 답안.
 *
 * 화면의 입력 칸 이름은 answers[문항ID] 이고, Spring 이 아래 Map 에 담아 준다.
 *   예) answers[31]=2, answers[32]=1/2 → 31번 문항(객관식)은 2번, 32번 문항(주관식)은 1/2
 * 풀지 않은 문항은 값이 없거나 빈 문자열이다.
 *
 * 시험 중에는 입력 오류로 화면을 다시 보여주지 않도록 별도 검증을 하지 않고, 서비스에서 정리해서 채점한다.
 */
@Getter
@Setter
@NoArgsConstructor
public class MockTestSubmitForm {

    // key: 문항 ID (MockTestProblem.id), value: 제출한 답
    private Map<Long, String> answers = new HashMap<>();
}
