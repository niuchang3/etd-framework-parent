package org.etd.compliance.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.model.ReleaseEvent;

/** 封存正文仅按单个版本读取。变更前在数据库串行化发布操作。 */
public interface ComplianceRuleReleaseMapper extends BaseMapper<ComplianceRuleReleaseEntity> {
    /** 一次性获取实际工作目录。 */
    String capture();

    /** 获取唯一生效版本及正文。 */
    ComplianceRuleReleaseEntity selectActive();

    /** 读取单一封存供校验、回滚或历史查阅。 */
    ComplianceRuleReleaseEntity selectByVersion(@Param("name") String name);

    /** 早期只登记发布事件的版本名也不可重新使用。 */
    boolean existsVersion(@Param("name") String name);

    /** 串行化人工操作和排期执行，必须在写事务内调用。 */
    List<Long> lockReleaseIds();

    /** 只修改状态元数据，按乐观锁版本拒绝重复操作。 */
    int updateLifecycle(ComplianceRuleReleaseEntity release);

    /** 获取最近操作事件，保留回滚前的切换历史。 */
    List<ReleaseEvent> selectEventList();
}
