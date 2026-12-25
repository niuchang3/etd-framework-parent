package org.etd.compliance.engine.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 发布生命周期，与单条规则检测结论相互独立。 */
@Getter
@RequiredArgsConstructor
public enum RuleReleaseStatus {
    /** 内容已封存，尚未确认回归。 */
    DRAFT("DRAFT"),
    /** 已完成核实，可安排上线。 */
    VERIFIED("VERIFIED"),
    /** 已批准在指定时间生效。 */
    SCHEDULED("SCHEDULED"),
    /** 唯一允许装载到扫描引擎的版本。 */
    PUBLISHED("PUBLISHED"),
    /** 曾经生效，只能经显式回滚再激活。 */
    RETIRED("RETIRED");

    private final String code;

    /** 比较数据库中保存的显式状态码。 */
    public boolean matches(String value) {
        return code.equals(value);
    }
}
