package com.jnu.campus.mutual.web;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.service.MatchService;
import com.jnu.campus.mutual.service.OrderService;
import lombok.Data;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orders;
    private final MatchService match;

    public OrderController(OrderService orders, MatchService match) {
        this.orders = orders;
        this.match = match;
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody OrderService.CreateIn body) {
        return orders.create(body, AuthContext.require());
    }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String status,
                                    @RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) Integer days,
                                    @RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return orders.list(status, keyword, page, size, days, AuthContext.require());
    }

    /** 必须声明在 /{id} 之前语义更清晰（Spring 也会优先匹配字面路径）。 */
    @GetMapping("/mine")
    public Map<String, Object> mine(@RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "200") int size) {
        return orders.mine(page, size, AuthContext.require());
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable long id) {
        return orders.detail(id);
    }

    /** 工单时间线（发布/接单/完成），适老端展示用。 */
    @GetMapping("/{id}/timeline")
    public java.util.List<Map<String, Object>> timeline(@PathVariable long id) {
        return orders.timeline(id);
    }

    @PostMapping("/{id}/confirm")
    public Map<String, Object> confirm(@PathVariable long id,
                                       @RequestBody OrderService.ConfirmIn body) {
        return orders.confirm(id, body, AuthContext.require());
    }

    @PostMapping("/{id}/accept")
    public Map<String, Object> accept(@PathVariable long id) {
        return orders.accept(id, AuthContext.require());
    }

    @PostMapping("/{id}/complete")
    public Map<String, Object> complete(@PathVariable long id,
                                        @RequestBody(required = false) CompleteIn body) {
        return orders.complete(id, body == null ? null : body.getProof(), AuthContext.require());
    }

    @PostMapping("/{id}/rate")
    public Map<String, Object> rate(@PathVariable long id, @RequestBody RateIn body) {
        return orders.rate(id, body.getScore() == null ? 0 : body.getScore(),
                body.getComment(), AuthContext.require());
    }

    /** 智能匹配（新增）：Top-N 志愿者 + 分项权重解释。 */
    @GetMapping("/{id}/match")
    public Map<String, Object> match(@PathVariable long id,
                                     @RequestParam(defaultValue = "5") int limit) {
        return match.match(id, Math.min(Math.max(limit, 1), 20));
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CompleteIn {
        private String proof;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class RateIn {
        private Integer score;
        private String comment = "";
    }
}
