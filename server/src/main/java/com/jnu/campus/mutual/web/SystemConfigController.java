package com.jnu.campus.mutual.web;

import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.repository.AuditRepository;
import com.jnu.campus.mutual.service.ConfigService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 系统配置（仅管理员）：
 * <ul>
 *   <li>{@code /ai-config}：在线保存 AI 接入参数（即时生效，无需重启）；</li>
 *   <li>{@code /ai-config/test}：真实调用一次上游并返回诊断；</li>
 *   <li>{@code /ai-logs}：最近 AI 调用留痕；</li>
 *   <li>{@code /match-weights}：多要素匹配权重。</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/system")
public class SystemConfigController {

    private final ConfigService config;
    private final AuditRepository audit;

    public SystemConfigController(ConfigService config, AuditRepository audit) {
        this.config = config;
        this.audit = audit;
    }

    @GetMapping("/ai-config")
    public Map<String, Object> aiConfig() {
        return config.view();
    }

    @PutMapping("/ai-config")
    public Map<String, Object> saveAiConfig(@RequestBody Map<String, Object> body) {
        return config.saveAi(body, AuthContext.require().getUsername());
    }

    @PostMapping("/ai-config/test")
    public Map<String, Object> testAi(@RequestBody(required = false) Map<String, Object> body) {
        return config.testAi(body, AuthContext.require().getUsername());
    }

    @GetMapping("/ai-logs")
    public Map<String, Object> aiLogs(@RequestParam(defaultValue = "50") int limit) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", audit.aiLogs(Math.min(Math.max(limit, 1), 200)));
        out.put("stats_24h", audit.aiStats(24));
        return out;
    }

    @GetMapping("/match-weights")
    public Map<String, Object> matchWeights() {
        return config.matchWeightView();
    }

    @PutMapping("/match-weights")
    public Map<String, Object> saveMatchWeights(@RequestBody Map<String, Object> body) {
        return config.saveMatchWeights(body, AuthContext.require().getUsername());
    }
}
