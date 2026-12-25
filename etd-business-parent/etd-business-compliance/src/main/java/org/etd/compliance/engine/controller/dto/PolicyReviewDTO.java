package org.etd.compliance.engine.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 人工复核只提交裁决，不接收正文、影响、操作者或时间。
 * @param status 确认影响、无需修订或关联已发布版本
 * @param note 人工核实或发布验证依据
 * @param releaseVersion 仅结案时填写当前生效版本
 */
public record PolicyReviewDTO(@NotBlank String status, @NotBlank @Size(max = 1000) String note,
        @Size(max = 128) String releaseVersion) {
}
