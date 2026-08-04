package com.xd.kbgovernance.web;

import com.xd.kbgovernance.persistence.IssueRecordRepository;
import com.xd.kbgovernance.persistence.ReportRecordRepository;
import com.xd.kbgovernance.persistence.ScanRecordRepository;
import com.xd.kbgovernance.service.GovernanceScanService;
import com.xd.kbgovernance.web.dto.IssueRecordDto;
import com.xd.kbgovernance.web.dto.ScanRecordDto;
import com.xd.kbgovernance.web.mapper.GovernanceApiMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 治理结果查询与下载 API。
 * <p>
 * 主要下载接口：
 * <ul>
 *   <li>GET /api/scans/{scanId}/report —— 下载治理报告（Markdown）</li>
 *   <li>GET /api/scans/{scanId}/issues —— 下载问题条目清单（JSON）</li>
 *   <li>GET /api/scans/latest/report、/api/scans/latest/issues —— 下载最近一次扫描结果</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/scans")
@RequiredArgsConstructor
public class GovernanceApiController {

    private final ScanRecordRepository scanRepository;
    private final IssueRecordRepository issueRepository;
    private final ReportRecordRepository reportRepository;
    private final GovernanceApiMapper apiMapper;
    private final GovernanceScanService scanService;

    /** 按需触发一次治理扫描，返回扫描记录 ID（写库失败时 scanId 为 null，但文件产出仍保留） */
    @PostMapping("/run")
    public ResponseEntity<Map<String, Object>> runScan() {
        Long scanId = scanService.runScan();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", scanId != null);
        body.put("scanId", scanId);
        return ResponseEntity.accepted().body(body);
    }

    /** 扫描记录列表（含统计信息） */
    @GetMapping
    public List<ScanRecordDto> listScans() {
        return apiMapper.toScanDtoList(scanRepository.findAll());
    }

    /** 单次扫描记录详情 */
    @GetMapping("/{scanId}")
    public ResponseEntity<ScanRecordDto> getScan(@PathVariable Long scanId) {
        return scanRepository.findById(scanId)
                .map(r -> ResponseEntity.ok(apiMapper.toScanDto(r)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 单次扫描的问题明细（JSON 在线查看） */
    @GetMapping("/{scanId}/issue-list")
    public ResponseEntity<List<IssueRecordDto>> getIssueList(@PathVariable Long scanId) {
        if (scanRepository.findById(scanId).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(apiMapper.toIssueDtoList(issueRepository.findByScanIdOrderByIdAsc(scanId)));
    }

    /** 下载治理报告（Markdown 附件） */
    @GetMapping("/{scanId}/report")
    public ResponseEntity<byte[]> downloadReport(@PathVariable Long scanId) {
        return reportRepository.findByScanId(scanId)
                .map(r -> fileResponse(r.getReportMarkdown(),
                        "governance_report_" + scanId + ".md", "text/markdown"))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 下载问题条目清单（JSON 附件） */
    @GetMapping("/{scanId}/issues")
    public ResponseEntity<byte[]> downloadIssues(@PathVariable Long scanId) {
        return reportRepository.findByScanId(scanId)
                .map(r -> fileResponse(r.getIssuesJson(),
                        "issues_" + scanId + ".json", "application/json"))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 下载最近一次扫描的治理报告 */
    @GetMapping("/latest/report")
    public ResponseEntity<byte[]> downloadLatestReport() {
        return scanRepository.findTopByOrderByIdDesc()
                .flatMap(scan -> reportRepository.findByScanId(scan.getId()))
                .map(r -> fileResponse(r.getReportMarkdown(), "governance_report.md", "text/markdown"))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 下载最近一次扫描的问题条目清单 */
    @GetMapping("/latest/issues")
    public ResponseEntity<byte[]> downloadLatestIssues() {
        return scanRepository.findTopByOrderByIdDesc()
                .flatMap(scan -> reportRepository.findByScanId(scan.getId()))
                .map(r -> fileResponse(r.getIssuesJson(), "issues.json", "application/json"))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private ResponseEntity<byte[]> fileResponse(String content, String filename, String mediaType) {
        if (content == null) {
            return ResponseEntity.notFound().build();
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(mediaType + ";charset=UTF-8"))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }
}
