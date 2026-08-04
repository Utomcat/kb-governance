package com.xd.kbgovernance.persistence.mapper;

import com.xd.kbgovernance.model.Issue;
import com.xd.kbgovernance.model.Recommendation;
import com.xd.kbgovernance.persistence.entity.IssueRecord;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 持久化映射器：领域模型（Issue + Recommendation）→ 问题条目实体（IssueRecord）。
 * id / scanId 由持久化服务在保存时回填。
 */
@Mapper
public interface GovernanceRecordMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "scanId", ignore = true)
    @Mapping(target = "issueType", source = "issue.type")
    @Mapping(target = "priority", source = "issue.priority")
    @Mapping(target = "recommendationAction", source = "recommendation.action")
    @Mapping(target = "recommendationDetail", source = "recommendation.detail")
    @Mapping(target = "suggestedAnswer", source = "recommendation.suggestedAnswer")
    IssueRecord toIssueRecord(Issue issue, Recommendation recommendation);
}
