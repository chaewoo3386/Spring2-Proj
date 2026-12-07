package com.transfermath.dto;

import java.util.List;
import java.util.Map;

import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.MathSubject;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 오답노트 목록 화면에 보여줄 내용 (WrongAnswerService.findList).
 *
 * 버튼 옆의 개수는 "그 버튼을 누르면 보이는 개수"이다.
 *  - 과목별 개수: 지금 고른 상태(복습할 문제 / 모든 문제)로 센다
 *  - 상태별 개수: 지금 고른 과목 안에서 센다
 */
@Getter
@RequiredArgsConstructor
public class WrongAnswerListView {

    private final List<WrongAnswer> wrongAnswers;        // 조건에 맞는 오답노트 (최근 순)
    private final Map<MathSubject, Long> subjectCounts;  // 과목 → 개수 (4과목이 모두 들어 있다)
    private final long subjectTotal;                     // 과목 '전체' 버튼의 개수
    private final long notReviewedCount;                 // '복습할 문제' 버튼의 개수 (고른 과목 안)
    private final long totalCount;                       // '모든 문제' 버튼의 개수 (고른 과목 안)
}
