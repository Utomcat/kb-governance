package com.xd.kbgovernance.persistence;

import com.xd.kbgovernance.persistence.entity.IssueRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 问题条目记录数据访问。
 */
public interface IssueRecordRepository extends JpaRepository<IssueRecord, Long> {

    List<IssueRecord> findByScanIdOrderByIdAsc(Long scanId);
}
