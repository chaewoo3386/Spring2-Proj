package com.transfermath.entity;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import com.transfermath.entity.enums.Difficulty;
import com.transfermath.entity.enums.MathSubject;
import com.transfermath.entity.enums.ProblemType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 편입수학 문제 Entity (PROBLEMS 테이블).
 *
 * 수식은 LaTeX 문법으로 저장한다. 예) 다음 값을 구하시오. $\int_0^1 x^2\,dx$
 * (화면에서는 MathJax 가 $...$ 부분을 수식으로 그린다: templates/fragments/mathjax.html)
 * 생성 시각/수정 시각(created_at, updated_at)은 BaseTimeEntity 에서 물려받는다.
 */
@Entity
@Table(name = "problems")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA가 사용하는 기본 생성자 (외부에서 new Problem() 사용 금지)
public class Problem extends BaseTimeEntity {

    // PK: Oracle 시퀀스 PROBLEMS_SEQ 로 1씩 증가하는 번호를 만든다
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "problems_seq_generator")
    @SequenceGenerator(name = "problems_seq_generator", sequenceName = "problems_seq", allocationSize = 1)
    @Column(name = "problem_id")
    private Long id;

    // 문제 제목 (목록/오답노트에서 보여줄 짧은 이름. 예: "정적분 계산")
    @Column(nullable = false, length = 200)
    private String title;

    // 문제 본문. 수식이 많아 길어질 수 있으므로 CLOB 으로 저장 (VARCHAR2는 최대 4000byte)
    @Lob
    @Column(nullable = false)
    private String content;

    // 과목 (미적분, 선형대수 등)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MathSubject subject;

    // 난이도 (상/중/하)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Difficulty difficulty;

    // 문제 유형 (객관식/주관식)
    @Enumerated(EnumType.STRING)
    @Column(name = "problem_type", nullable = false, length = 20)
    private ProblemType type;

    // 객관식 보기 (편입수학은 4지선다/5지선다라 최대 5개. 주관식이면 모두 null)
    @Column(length = 500)
    private String choice1;

    @Column(length = 500)
    private String choice2;

    @Column(length = 500)
    private String choice3;

    @Column(length = 500)
    private String choice4;

    @Column(length = 500)
    private String choice5;

    // 정답. 객관식: 보기 번호("3"), 주관식: 답 그대로("1/2")
    @Column(nullable = false, length = 200)
    private String answer;

    // 해설 (선택). 풀이 과정이 길어질 수 있으므로 CLOB
    @Lob
    private String explanation;

    // 출처 (선택). 예: "2024 ○○대 편입 기출 12번"
    @Column(length = 200)
    private String source;

    @Builder
    public Problem(String title, String content, MathSubject subject, Difficulty difficulty, ProblemType type,
                   String choice1, String choice2, String choice3, String choice4, String choice5,
                   String answer, String explanation, String source) {
        this.title = title;
        this.content = content;
        this.subject = subject;
        this.difficulty = difficulty;
        this.type = type;
        this.choice1 = choice1;
        this.choice2 = choice2;
        this.choice3 = choice3;
        this.choice4 = choice4;
        this.choice5 = choice5;
        this.answer = answer;
        this.explanation = explanation;
        this.source = source;
    }

    // 문제 수정 (관리자 문제 수정 화면에서 사용). save() 를 다시 호출하지 않아도 변경 감지로 UPDATE 된다.
    public void update(String title, String content, MathSubject subject, Difficulty difficulty, ProblemType type,
                       String choice1, String choice2, String choice3, String choice4, String choice5,
                       String answer, String explanation, String source) {
        this.title = title;
        this.content = content;
        this.subject = subject;
        this.difficulty = difficulty;
        this.type = type;
        this.choice1 = choice1;
        this.choice2 = choice2;
        this.choice3 = choice3;
        this.choice4 = choice4;
        this.choice5 = choice5;
        this.answer = answer;
        this.explanation = explanation;
        this.source = source;
    }

    /**
     * 입력된 보기만 순서대로 반환한다. (null 인 보기는 제외)
     * 화면에서 th:each 로 보기를 출력할 때 사용한다. 주관식이면 빈 리스트.
     */
    public List<String> getChoices() {
        return Stream.of(choice1, choice2, choice3, choice4, choice5)
                .filter(Objects::nonNull)
                .toList();
    }
}
