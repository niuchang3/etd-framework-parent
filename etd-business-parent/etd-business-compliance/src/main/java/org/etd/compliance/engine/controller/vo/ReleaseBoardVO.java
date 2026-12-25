package org.etd.compliance.engine.controller.vo;

import java.util.List;
import org.etd.compliance.engine.model.ReleaseEvent;

/**
 * 发布工作台，同屏对照全局状态与处理本次请求的节点。
 * @param nodeVersion 本节点已加载版本
 * @param nodeHash 本节点快照摘要
 * @param versions 全部封存版本，按创建时间倒序
 * @param events 最近发布事件
 */
public record ReleaseBoardVO(String nodeVersion, String nodeHash, List<RuleReleaseVO> versions,
        List<ReleaseEvent> events) {
}
