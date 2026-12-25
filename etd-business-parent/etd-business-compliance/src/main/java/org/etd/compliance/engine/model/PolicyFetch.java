package org.etd.compliance.engine.model;

/** 单个授权地址的抓取结果，失败不携带正文。
 * @param status HTTP 状态，未取得响应时为 0
 * @param url 实际访问地址
 * @param text 规范化的正文
 * @param error 可向管理员展示的失败原因
 */
public record PolicyFetch(int status, String url, String text, String error) {
}
