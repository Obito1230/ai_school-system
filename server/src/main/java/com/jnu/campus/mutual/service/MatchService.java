package com.jnu.campus.mutual.service;

import com.jnu.campus.mutual.common.ApiException;
import com.jnu.campus.mutual.domain.User;
import com.jnu.campus.mutual.domain.WorkOrder;
import com.jnu.campus.mutual.repository.OrderRepository;
import com.jnu.campus.mutual.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 多要素加权匹配（申报书研究点 3）：技能匹配 / 信用分 / 完成率 / 空闲度。
 *
 * <p>打分与排序完全由确定性规则引擎完成，不调用生成式模型；
 * 每个结果都给出权重、分项贡献与理由，满足"推荐可解释"。</p>
 */
@Service
public class MatchService {

    private static final List<String> COMPLETED = Arrays.asList("completed", "evaluated");
    private static final List<String> ACCEPTED = Arrays.asList("accepted", "in_progress", "completed", "evaluated");
    private static final List<String> BUSY = Arrays.asList("accepted", "in_progress");

    private final OrderRepository orders;
    private final UserRepository users;
    private final ConfigService configService;

    public MatchService(OrderRepository orders, UserRepository users, ConfigService configService) {
        this.orders = orders;
        this.users = users;
        this.configService = configService;
    }

    public Map<String, Object> match(long orderId, int limit) {
        WorkOrder order = orders.findById(orderId);
        if (order == null) {
            throw ApiException.notFound("工单不存在");
        }
        double[] w = configService.matchWeights();
        List<User> candidates = users.listCandidates(order.getRequesterId());
        List<Map<String, Object>> items = new ArrayList<>();

        for (User u : candidates) {
            int completed = orders.countByVolunteer(u.getId(), COMPLETED);
            int accepted = orders.countByVolunteer(u.getId(), ACCEPTED);
            int sameType = orders.countByVolunteerAndType(u.getId(), order.getTaskType(), COMPLETED);
            int busy = orders.countByVolunteer(u.getId(), BUSY);

            double skill = sameType > 0 ? Math.min(1.0, 0.6 + 0.1 * sameType) : 0.5;
            double credit = Math.min(1.0, u.getCreditScore() / 120.0);
            double completion = accepted == 0 ? 0.9 : Math.min(1.0, completed * 1.0 / accepted);
            double availability = Math.max(0.2, 1.0 - 0.3 * busy);

            double total = w[0] * skill + w[1] * credit + w[2] * completion + w[3] * availability;

            Map<String, Object> explain = new LinkedHashMap<>();
            explain.put("技能匹配", factor(w[0], skill, "同类完成 " + sameType + " 单"));
            explain.put("信用分", factor(w[1], credit, "当前 " + u.getCreditScore() + " 分"));
            explain.put("完成率", factor(w[2], completion, completed + "/" + accepted + " 单"));
            explain.put("空闲度", factor(w[3], availability, busy == 0 ? "当前无进行中任务" : "进行中 " + busy + " 单"));

            List<String> reasons = new ArrayList<>();
            if (sameType > 0) {
                reasons.add("完成过 " + sameType + " 单「" + order.getTaskType() + "」同类任务");
            }
            if (u.getCreditScore() >= 105) {
                reasons.add("信用分 " + u.getCreditScore() + "，履约记录良好");
            }
            if (busy == 0) {
                reasons.add("当前无进行中任务，可立即接单");
            }
            if (completion >= 0.95 && accepted > 0) {
                reasons.add("历史完成率 " + Math.round(completion * 100) + "%");
            }
            if (reasons.isEmpty()) {
                reasons.add("暂无历史履约记录，按基础权重参与排序");
            }

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("user_id", u.getId());
            item.put("username", u.getUsername());
            item.put("real_name", u.getRealName());
            item.put("tenant_id", u.getTenantId());
            item.put("credit_score", u.getCreditScore());
            item.put("score", round4(total));
            item.put("explain", explain);
            item.put("reasons", reasons);
            items.add(item);
        }

        items.sort((a, b) -> Double.compare((double) b.get("score"), (double) a.get("score")));
        if (items.size() > limit) {
            items = new ArrayList<>(items.subList(0, limit));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("order_id", order.getId());
        out.put("task_type", order.getTaskType());
        out.put("engine", "deterministic-weighted");
        Map<String, Object> weights = new LinkedHashMap<>();
        weights.put("skill", round4(w[0]));
        weights.put("credit", round4(w[1]));
        weights.put("completion", round4(w[2]));
        weights.put("availability", round4(w[3]));
        out.put("weights", weights);
        out.put("items", items);
        out.put("note", "打分由确定性规则引擎计算，不调用生成式模型；权重可在管理端「智能匹配」调整。");
        return out;
    }

    private static Map<String, Object> factor(double weight, double value, String detail) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("weight", round4(weight));
        m.put("value", round4(value));
        m.put("contribution", round4(weight * value));
        m.put("detail", detail);
        return m;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
