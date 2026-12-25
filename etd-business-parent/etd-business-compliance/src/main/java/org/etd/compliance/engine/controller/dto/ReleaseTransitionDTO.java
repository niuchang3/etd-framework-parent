package org.etd.compliance.engine.controller.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * 操作必须绑定审核时看到的目标修订和当前生效修订，防止旧页面覆盖他人发布。
 * @param revision 目标修订序号
 * @param activeVersion 生效版本
 * @param activeRevision 生效版本修订序号
 * @param targetStatus 申请切换的生命周期状态
 * @param verificationRef 核实和回归记录，仅核实时填写
 * @param scheduledAt 排期时刻，仅排期时填写
 */
public record ReleaseTransitionDTO(@NotNull @Min(0) Integer revision,
        @NotBlank String activeVersion, @NotNull @Min(0) Integer activeRevision,
        @NotBlank String targetStatus, @Size(max = 500) String verificationRef, Instant scheduledAt) {
}
