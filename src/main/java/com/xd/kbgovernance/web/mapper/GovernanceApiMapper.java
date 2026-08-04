package com.xd.kbgovernance.web.mapper;

import com.xd.kbgovernance.persistence.entity.IssueRecord;
import com.xd.kbgovernance.persistence.entity.ScanRecord;
import com.xd.kbgovernance.web.dto.IssueRecordDto;
import com.xd.kbgovernance.web.dto.ScanRecordDto;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * API 层映射器：JPA 实体 → 对外 DTO。
 * componentModel 由编译参数 -Amapstruct.defaultComponentModel=spring 统一指定为 spring。
 */
@Mapper
public interface GovernanceApiMapper {

    ScanRecordDto toScanDto(ScanRecord record);

    List<ScanRecordDto> toScanDtoList(List<ScanRecord> records);

    IssueRecordDto toIssueDto(IssueRecord record);

    List<IssueRecordDto> toIssueDtoList(List<IssueRecord> records);
}
