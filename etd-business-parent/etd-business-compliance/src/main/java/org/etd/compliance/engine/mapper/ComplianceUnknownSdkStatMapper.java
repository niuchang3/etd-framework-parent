package org.etd.compliance.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.time.Instant;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.etd.compliance.engine.entity.ComplianceUnknownSdkStatEntity;

/** 未知 SDK 频次统计 Mapper。 */
public interface ComplianceUnknownSdkStatMapper extends BaseMapper<ComplianceUnknownSdkStatEntity> {

    /** 原子累加未知 SDK 出现频次，避免并发扫描触发唯一索引冲突。 */
    @Insert("""
            insert into compliance_unknown_sdk_stat
                (id, create_time, update_time, data_status, del_flag, version,
                 platform, raw_identifier, hit_count, last_seen_at)
            values
                (#{id}, #{now}, #{now}, 1, 0, 0,
                 #{platform}, #{rawIdentifier}, 1, #{now})
            on conflict (platform, raw_identifier) where del_flag = 0
            do update set
                hit_count = compliance_unknown_sdk_stat.hit_count + 1,
                last_seen_at = #{now},
                update_time = #{now}
            """)
    int upsertHitCount(
            @Param("id") Long id,
            @Param("platform") String platform,
            @Param("rawIdentifier") String rawIdentifier,
            @Param("now") Instant now);
}
