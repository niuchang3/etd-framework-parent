package org.etd.compliance.engine.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 合规在线探测器超时与响应大小限制配置。 */
@Data
@Component
@ConfigurationProperties(prefix = "etd.compliance.probe")
public class ComplianceProbeProperties {

    /** HTTP 连接超时时间（毫秒）。 */
    private int connectTimeoutMs = 5000;

    /** HTTP 读取超时时间（毫秒）。 */
    private int readTimeoutMs = 8000;

    /** 政策帮助中心的静态 HTML 含较大的脚本和样式，单独限制响应字节数。 */
    private int policyMaxBodyBytes = 4194304;

    /** 单次探测响应体最大读取字节数。 */
    private int maxBodyBytes = 524288;
}
