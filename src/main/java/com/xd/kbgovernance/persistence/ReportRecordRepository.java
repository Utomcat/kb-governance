package com.xd.kbgovernance.persistence;

import com.xd.kbgovernance.persistence.entity.ReportRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 报告记录数据访问。
 */
public interface ReportRecordRepository extends JpaRepository<ReportRecord, Long> {

    Optional<ReportRecord> findByScanId(Long scanId);
}
