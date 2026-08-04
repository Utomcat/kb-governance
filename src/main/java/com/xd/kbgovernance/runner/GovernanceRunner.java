package com.xd.kbgovernance.runner;

import com.xd.kbgovernance.service.GovernanceScanService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * 启动入口：应用启动后自动触发一次治理扫描。
 * <p>
 * 扫描逻辑统一收敛在 {@link GovernanceScanService}，
 * 除启动自动执行外，也可经 REST API（POST /api/scans/run）按需触发。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GovernanceRunner implements CommandLineRunner {

    private final GovernanceScanService scanService;

    @Override
    public void run(String @NonNull ... args) {
        scanService.runScan();
    }
}
