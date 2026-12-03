package com.jnu.campus.mutual.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 轻量定时任务：只做"超时默认好评"这一件事。
 * 不引入调度框架，失败也只记日志，不影响主流程。
 */
@Component
public class ScheduledJobs {

    private static final Logger log = LoggerFactory.getLogger(ScheduledJobs.class);

    private final OrderService orders;

    public ScheduledJobs(OrderService orders) {
        this.orders = orders;
    }

    /** 每小时补一次：completed 超过 7 天仍未评价的工单。 */
    @Scheduled(initialDelay = 120_000, fixedDelay = 3_600_000)
    public void autoRateExpiredOrders() {
        try {
            int n = orders.autoRateExpired(7);
            if (n > 0) {
                log.info("超时默认好评：处理 {} 条工单", n);
            }
        } catch (RuntimeException e) {
            log.warn("超时默认好评执行失败：{}", e.getMessage());
        }
    }
}
