package com.jnu.campus.mutual;

import com.jnu.campus.mutual.config.DotenvLoader;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * AI 赋能的校园互助服务平台 · Java 后端入口。
 *
 * <p>启动前先加载项目根目录的 .env（不覆盖已有的系统环境变量），
 * 保证 API Key 等敏感配置与代码、仓库分离。</p>
 */
@SpringBootApplication
// 启用定时任务：超时工单收口、信用分恢复等
@EnableScheduling
public class CampusMutualApplication {

    public static void main(String[] args) {
        DotenvLoader.load();
        SpringApplication.run(CampusMutualApplication.class, args);
    }
}
