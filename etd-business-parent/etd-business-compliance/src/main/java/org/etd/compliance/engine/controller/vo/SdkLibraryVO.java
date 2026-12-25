package org.etd.compliance.engine.controller.vo;

import java.util.List;
import java.util.Map;
import org.etd.compliance.engine.model.AppleSdkList;
import org.etd.compliance.engine.model.SdkCatalogModel;

/**
 * 当前生效的 SDK 知识库。
 * @param releaseVersion 规则版本
 * @param snapshotHash 封存摘要
 * @param appleList 当前独立清单基准
 * @param coveredAppleModules 规范名回放唯一命中的模块
 * @param modules 模块档案
 * @param ruleCodes 模块或其分类被条件显式引用的规则编码，不表示已触发
 */
public record SdkLibraryVO(String releaseVersion, String snapshotHash, List<SdkCatalogModel> modules,
        Map<String, List<String>> ruleCodes, AppleSdkList appleList, List<String> coveredAppleModules) {
}
