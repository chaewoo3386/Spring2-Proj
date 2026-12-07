package com.transfermath.dto.form;

import com.transfermath.entity.enums.ReportType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 문제 오류 신고 폼 (학생).
 */
@Getter
@Setter
public class ProblemReportForm {

    @NotNull(message = "신고 종류를 골라 주세요.")
    private ReportType type;

    @NotBlank(message = "어디가 잘못됐는지 적어 주세요.")
    @Size(max = 1000, message = "내용은 1000자 이하로 입력해 주세요.")
    private String content;
}
