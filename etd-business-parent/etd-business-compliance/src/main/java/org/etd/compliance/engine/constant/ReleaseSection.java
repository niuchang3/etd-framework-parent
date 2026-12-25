package org.etd.compliance.engine.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 封存视图中的数据集及审核时显示的业务编码字段。 */
@Getter
@RequiredArgsConstructor
public enum ReleaseSection {
    RULES("rules", "规则", "ruleCode"),
    TEXTS("texts", "文案", "ruleId"),
    CATEGORIES("categories", "分类", "categoryCode"),
    APPLE_LISTS("appleLists", "Apple SDK 基准", "edition"),
    SDKS("sdks", "SDK", "sdkCode"),
    TRADEMARKS("trademarks", "商标", "brandCode"),
    SOURCES("sources", "官方文件", "sourceCode"),
    CLAUSES("clauses", "条款", "clauseCode"),
    REQUIREMENTS("requirements", "义务", "requirementCode"),
    CHECKPOINTS("checkpoints", "检查点", "checkpointCode"),
    LINKS("links", "政策关联", "checkpointCode");

    /** 数据库视图为每个冻结条目保留的原始主键。 */
    public static final String ROW_ID = "id";
    private final String key;
    private final String title;
    private final String codeField;
}
