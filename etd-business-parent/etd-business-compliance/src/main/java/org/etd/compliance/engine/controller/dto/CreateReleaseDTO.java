package org.etd.compliance.engine.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 封存当前工作目录，版本不能重复。
 * @param releaseVersion 发布版本号
 * @param changeSummary 人工记录变更原因及范围
 */
public record CreateReleaseDTO(
        @NotBlank @Pattern(regexp = "[0-9][a-zA-Z0-9._-]{0,31}") String releaseVersion,
        @NotBlank @Size(max = 500) String changeSummary) {
}
