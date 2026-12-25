package org.etd.compliance.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.etd.compliance.engine.entity.ComplianceScanHistoryEntity;
import org.etd.compliance.engine.model.PolicyRecheck;

/** 合规预检扫描历史记录 Mapper。 */
public interface ComplianceScanHistoryMapper extends BaseMapper<ComplianceScanHistoryEntity> {
    /** 只查结案前已检查过关联规则且尚未复扫的可识别构建。 */
    List<PolicyRecheck> selectRecheckList(@Param("changeId") Long changeId, @Param("before") Long before,
            @Param("limit") int limit);
}
