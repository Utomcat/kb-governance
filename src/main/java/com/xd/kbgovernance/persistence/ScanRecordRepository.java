package com.xd.kbgovernance.persistence;

import com.xd.kbgovernance.persistence.entity.ScanRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 扫描记录数据访问。
 */
public interface ScanRecordRepository extends JpaRepository<ScanRecord, Long> {

    /** 最近一次扫描记录 */
    Optional<ScanRecord> findTopByOrderByIdDesc();
}
