package org.etd.compliance.engine.controller.dto;

import lombok.Data;
import lombok.ToString;

/** Apple App Store Connect 只读 API 凭证（仅当次请求内存签发短效 JWT，绝不落库）。 */
@Data
public class AppleStoreConnectCredentialDTO {

    /** App Store Connect Issuer ID (UUID)。 */
    private String issuerId;

    /** App Store Connect API Key ID。 */
    private String keyId;

    /** AuthKey_XXXX.p8 私钥 PEM 内容（严禁记录到日志或落库）。 */
    @ToString.Exclude
    private String privateKeyPem;
}
