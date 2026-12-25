package org.etd.compliance.engine.controller.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import lombok.Data;

/** 商店公开查询与官方只读 API 实时探测结果视图。 */
@Data
public class StoreApiProbeVO {

    /** 数据来源模式：APPLE_PUBLIC_LOOKUP / APPLE_APP_STORE_CONNECT / GOOGLE_PLAY_API。 */
    private String provider;

    /** 是否成功连通并拉取到数据。 */
    private boolean connected;

    /** 探测失败时的脱敏错误原因。 */
    private String errorMessage;

    /** 从商店拉取到的应用名称。 */
    private String storeAppName;

    /** 从商店拉取到的当前版本号。 */
    private String storeVersion;

    /** 最近一次商店发布时间（ISO-8601）。 */
    private String lastUpdatedAt;

    /** 商店版本的描述，仅用于对照，不回填待审版本。 */
    private String storeDescription;

    /** 商店版本登记的支持页面。 */
    private String storeSupportUrl;

    /** 商店公开或后台配置的年龄分级。 */
    private String ageRating;

    /** 两类产品及关联订阅清单是否均已完整拉取。 */
    private boolean iapQueryComplete;

    /** 只用于匹配本次送审产品，不返回整个商店的商品清单。 */
    @JsonIgnore
    private final Map<String, String> iapProductStates = new LinkedHashMap<>();

    /** 两项 28 天加权指标的统计截止日（含当天，洛杉矶时间）。 */
    private LocalDate vitalsWindowEnd;

    /** Apple 2.1：App Store Connect 审核详情中是否已配置演示账号。 */
    private Boolean demoAccountConfigured;

    /** Google Play Vitals：近 28 天用户感知崩溃率（0.0109 表示 1.09%）。 */
    private Double userPerceivedCrashRate;

    /** Google Play Vitals：近 28 天用户感知 ANR 率（0.0047 表示 0.47%）。 */
    private Double userPerceivedAnrRate;

    /** Google Play：检出配置异常的订阅商品列表。 */
    private List<String> playSubscriptionIssues = new ArrayList<String>();
}
