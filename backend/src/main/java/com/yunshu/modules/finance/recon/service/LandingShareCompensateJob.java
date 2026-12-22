package com.yunshu.modules.finance.recon.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 落货分成补偿任务（README §3.9.2）：扫描 status ∈ {NULL,0,2} 的配载单元，
 * 对已发车未关闭的车次幂等重算。逐车次独立事务，单车失败不影响其它车次。
 * <p>
 * 重试节流靠 landing_share_calc_at 退避（10 分钟），不新增重试次数字段；
 * 配置长期不修好时每 10 分钟记一条 error 日志，由运维日志告警兜住。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LandingShareCompensateJob {

    private final LandingShareService landingShareService;

    @Scheduled(cron = "0 */10 * * * ?")
    public void compensate() {
        List<Long> tripIds;
        try {
            tripIds = landingShareService.pendingTripIds();
        } catch (RuntimeException e) {
            log.error("落货分成补偿：待补偿车次扫描失败", e);
            return;
        }
        for (Long tripId : tripIds) {
            try {
                landingShareService.compensateTrip(tripId);
            } catch (RuntimeException e) {
                log.error("落货分成补偿失败 tripId={}", tripId, e);
            }
        }
    }
}
