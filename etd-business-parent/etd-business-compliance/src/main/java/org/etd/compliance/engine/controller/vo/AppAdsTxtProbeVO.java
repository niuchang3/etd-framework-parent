package org.etd.compliance.engine.controller.vo;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** 官网 app-ads.txt 与 robots.txt 在线探测结果视图。 */
@Data
public class AppAdsTxtProbeVO {

    private String domain;
    private String appAdsTxtUrl;
    private boolean appAdsTxtReachable;
    private int appAdsTxtHttpStatus;
    private boolean robotsTxtBlockingAppAds;
    private List<String> foundAdDomains = new ArrayList<String>();
    private List<String> missingAdDomains = new ArrayList<String>();
    private String errorMessage;

    private String privacyPolicyUrl;
    private boolean privacyPolicyHttps;
    private boolean privacyPolicyReachable;
    /** 已取得可分析的静态正文，区别于仅有 HTTP 响应或脚本外壳。 */
    private boolean privacyPolicyTextAvailable;
    private int privacyPolicyHttpStatus;
    private String privacyPolicyError;
    private List<String> privacyPolicyMissingSdkMentions = new ArrayList<String>();
    private List<String> privacyPolicyMissingEntityInfo = new ArrayList<String>();

    private String deepLinkWellKnownUrl;
    private int deepLinkHttpStatus;
    private boolean deepLinkReachable;
    private boolean deepLinkAppIdMatched;
    private String deepLinkError;

    private String adLandingPageUrl;
    private boolean adLandingPageHttps;
    private boolean adLandingPageReachable;
    private boolean adLandingPageTextAvailable;
    private int adLandingPageHttpStatus;
    private int adLandingPageRedirectCount;
    private boolean adLandingPageCrossDomainRedirect;
    private String adLandingPageFinalUrl;
    private List<String> adLandingPageMissingElements = new ArrayList<String>();
    private String adLandingPageError;

    private String supportUrl;
    private boolean supportUrlHttps;
    private boolean supportUrlReachable;
    private int supportUrlHttpStatus;
    private String supportUrlError;
}
