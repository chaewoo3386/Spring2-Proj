package com.transfermath.dto.form;

import com.transfermath.entity.enums.ReportStatus;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 문제 오류 신고 처리 폼 (관리자). 처리 완료 또는 반려를 고르고 답변을 남긴다.
 * 반려할 때는 답변(이유)이 꼭 있어야 한다 (ProblemReportService.process 에서 확인).
 */
@Getter
@Setter
public class ReportProcessForm {

    @NotNull(message = "처리 결과를 골라 주세요.")
    private ReportStatus status;

    @Size(max = 500, message = "답변은 500자 이하로 입력해 주세요.")
    private String reply;
}
