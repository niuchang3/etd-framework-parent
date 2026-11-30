package org.etd.compliance.engine.controller.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** 在线探测 app-ads.txt 与 robots.txt 的请求体。 */
@Data
public class ProbeDomainRequestDTO {

    /** 开发者官网域名，如 example.com。 */
    @NotBlank(message = "domain 不能为空")
    private String domain;

    /** 需要交叉核验的广告平台授权域名列表，如 ["google.com", "applovin.com"]。 */
    private List<String> expectedAdDomains = new ArrayList<String>();
}
