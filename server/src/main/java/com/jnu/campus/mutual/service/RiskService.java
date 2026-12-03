package com.jnu.campus.mutual.service;

import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.stereotype.Service;

import com.jnu.campus.mutual.domain.RiskRule;
import com.jnu.campus.mutual.repository.RuleRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 风险分级：管理员规则表优先，未命中时按紧急程度兜底。
 * 与旧版一致，分级结果不依赖生成式模型（R14 确定性要求）。
 */
@Service
public class RiskService {

    private final RuleRepository rules;
    private final ConditionEvaluator evaluator;

    public RiskService(RuleRepository rules, ConditionEvaluator evaluator) {
        this.rules = rules;
        this.evaluator = evaluator;
    }

    public RiskDecision decide(String taskType, String urgency, String scope) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("task_type", nvl(taskType));
        env.put("urgency", nvl(urgency));
        env.put("scope", nvl(scope));

        List<RiskRule> all = rules.riskRules();
        for (RiskRule rule : all) {
            try {
                if (evaluator.evaluate(rule.getCondition(), env)) {
                    return new RiskDecision(rule.getLevel(), 0.92, rule.getAction(),
                            rule.getOfficialChannelRef(), rule.getId(), rule.getCondition());
                }
            } catch (RuntimeException ignored) {
                // 单条规则语法错误不影响其他规则；管理端保存时会做语法预校验
            }
        }
        if ("紧急".equals(urgency) || "特急".equals(urgency)) {
            return new RiskDecision("L2", 0.80, "warn_manual_review", "", null, "default:urgency");
        }
        return new RiskDecision("L1", 0.90, "auto_publish", "", null, "default:l1");
    }

    /** 保存规则前预校验，避免写入一条永远不生效的坏规则。 */
    public void validate(String condition) {
        evaluator.evaluate(condition, new LinkedHashMap<>());
    }

    /** 规则试跑：用同一条条件对指定工单求值，不落库、不影响真实分级。 */
    public boolean matches(String condition, String taskType, String urgency, String scope) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("task_type", nvl(taskType));
        env.put("urgency", nvl(urgency));
        env.put("scope", nvl(scope));
        return evaluator.evaluate(condition, env);
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    @Data
    @AllArgsConstructor
    public static class RiskDecision {
        private String level;
        private double confidence;
        private String action;
        private String officialChannelRef;
        private Long ruleId;
        private String matchedCondition;
    }
}
