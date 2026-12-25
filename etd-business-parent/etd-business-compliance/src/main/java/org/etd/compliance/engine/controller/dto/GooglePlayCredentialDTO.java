package org.etd.compliance.engine.controller.dto;

import lombok.Data;
import lombok.ToString;

/** Google Play Developer 只读 Service Account 凭证（仅当次请求内存换取短效 Token，绝不落库）。 */
@Data
public class GooglePlayCredentialDTO {

    /** Google Cloud Service Account JSON 原文（仅需只读权限，严禁记录到日志或落库）。 */
    @ToString.Exclude
    private String serviceAccountJson;
}
