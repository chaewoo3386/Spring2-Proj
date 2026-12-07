package com.transfermath.dto;

import org.springframework.web.util.UriComponentsBuilder;

import com.transfermath.entity.WrongAnswer;
import com.transfermath.entity.enums.MathSubject;

import lombok.Getter;

/**
 * 오답노트 목록의 보기 조건 (/wrong-answers?subject=CALCULUS&all=true).
 *  - subject : 과목 (없으면 전체). 오답노트는 틀린 문제의 과목으로 자동으로 나뉜다
 *  - all     : false = 복습할 문제만(기본), true = 복습 완료까지 모두
 */
@Getter
public class WrongAnswerFilter {

    private final MathSubject subject;
    private final boolean all;

    public WrongAnswerFilter(MathSubject subject, boolean all) {
        this.subject = subject;
        this.all = all;
    }

    // ===== 조건에 맞는지 (WrongAnswerService 가 목록과 개수를 셀 때 사용) =====

    public boolean matchesStatus(WrongAnswer wrongAnswer) {
        return all || !wrongAnswer.isReviewed();
    }

    public boolean matchesSubject(WrongAnswer wrongAnswer) {
        return subject == null || wrongAnswer.getProblem().getSubject() == subject;
    }

    // ===== 화면 링크 (다른 조건은 그대로 두고 하나만 바꾼 주소) =====

    public String link() {
        return build(subject, all);
    }

    public String withSubject(MathSubject newSubject) {
        return build(newSubject, all);
    }

    public String withAll(boolean newAll) {
        return build(subject, newAll);
    }

    private static String build(MathSubject subject, boolean all) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromPath("/wrong-answers");
        if (subject != null) {
            uri.queryParam("subject", subject.name());
        }
        if (all) {
            uri.queryParam("all", true);
        }
        return uri.build().toUriString();
    }
}
