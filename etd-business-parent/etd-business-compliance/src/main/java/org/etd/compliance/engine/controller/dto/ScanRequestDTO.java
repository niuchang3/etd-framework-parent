package org.etd.compliance.engine.controller.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;

/** 合规预检请求。未提交的证据保留 null，显式 false 和空集合表示已核实的否定结果。 */
@Data
public class ScanRequestDTO {

    /** 目标平台：ios 或 android。 */
    @NotBlank(message = "platform 不能为空")
    @Pattern(regexp = "ios|android")
    private String platform;

    /** 输入方式：binary 或 config。 */
    @Pattern(regexp = ComplianceEngineConstant.INPUT_MODE_BINARY + "|" + ComplianceEngineConstant.INPUT_MODE_CONFIG)
    private String inputMode = ComplianceEngineConstant.INPUT_MODE_CONFIG;

    /** 应用唯一标识（Bundle ID 或 Package Name）。 */
    @NotBlank(message = "appIdentifier 不能为空")
    @Size(max = 255)
    private String appIdentifier;

    /** 应用版本号。 */
    @Size(max = 64)
    private String appVersion;

    /** 本次待审构建唯一标识，须与证据所属构建匹配。 */
    @NotBlank
    @Pattern(regexp = EvidenceInputDTO.BUILD_PATTERN)
    private String buildIdentifier;

    /** 本次请求使用的采集协议版本，独立于执行器版本。 */
    @NotBlank
    private String evidenceProtocolVersion;

    /** 按来源保留每次观测。未提交的字段按未采集处理。 */
    @NotNull
    @Size(max = 512)
    private List<@NotNull @Valid EvidenceInputDTO> evidence;

    /** 跳过在线探测，不影响安装包和问卷判断。 */
    private Boolean skipDomainProbe;

    /** 是否探测应用深链。 */
    private Boolean checkDeepLinks;

    /** 免授权模式：是否开启公开商店页信息查询（如 iOS iTunes Lookup API，默认关闭避免离线单测发起外网请求）。 */
    private Boolean enablePublicStoreLookup;

    /** 深度体检模式（可选）：Apple App Store Connect 只读 API 凭证（内存用完即焚）。 */
    private AppleStoreConnectCredentialDTO appleStoreCredential;

    /** 深度体检模式（可选）：Google Play Developer 只读 Service Account 凭证（内存用完即焚）。 */
    private GooglePlayCredentialDTO googlePlayCredential;

    /** 采集协议没有扩展透传字段，拒绝自填可信度、异常原文或未声明的请求内容。 */
    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("采集协议中包含未声明的字段");
    }
}
