package org.etd.compliance.engine.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.etd.compliance.engine.model.PolicyChange;
import org.etd.compliance.engine.model.PolicyEvidence;
import org.etd.compliance.engine.model.PolicyObservation;

/** 基线与变化共用追加式存档，只能独立更新复核和结案字段。 */
public interface PolicyObservationMapper {
    /** 追加首次基线或内容变化。 */
    int insertObservation(PolicyObservation observation);

    /** 当前来源最近一次有效存档。 */
    PolicyObservation selectLatest(@Param("code") String code);

    /** 游标分页，不在列表读取大正文。 */
    List<PolicyChange> selectChangeList(@Param("code") String code, @Param("status") String status,
            @Param("before") Long before, @Param("limit") int limit);

    /** 仅允许查询有前一份正文的变化。 */
    PolicyChange selectChange(@Param("id") Long id);

    /** 按主键联查前后两份正文。 */
    PolicyEvidence selectEvidence(@Param("id") Long id);

    /** 只有未复核的官方变化可处置。 */
    int updateReview(@Param("id") Long id, @Param("status") String status,
            @Param("actor") Long actor, @Param("note") String note);

    /** 只有已确认影响的变化可绑定发布。 */
    int updateResolution(@Param("id") Long id, @Param("version") String version,
            @Param("actor") Long actor, @Param("note") String note);
}
