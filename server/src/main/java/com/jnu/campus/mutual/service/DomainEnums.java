package com.jnu.campus.mutual.service;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/** 业务枚举与状态机（对齐旧版，状态流转规则是安全硬约束，重构不得放宽）。 */
public final class DomainEnums {

    private DomainEnums() {
    }

    public static final Set<String> TASK_TYPES = new LinkedHashSet<>(Arrays.asList(
            "学业答疑", "生活互助", "后勤服务", "代办跑腿", "设备维修", "搬运协助",
            "教室清扫", "讲座会务", "其他"));

    public static final Set<String> URGENCIES = new LinkedHashSet<>(Arrays.asList("低", "普通", "特急"));

    public static final Set<String> ROLES = new LinkedHashSet<>(Arrays.asList("student", "senior", "admin"));

    public static final Set<String> STATUSES = new LinkedHashSet<>(Arrays.asList(
            "created", "ai_reviewing", "pending_manual_review", "blocked", "published", "matching",
            "accepted", "in_progress", "completed", "evaluated", "cancelled"));

    public static final String CREATED = "created";
    public static final String AI_REVIEWING = "ai_reviewing";
    public static final String PENDING_REVIEW = "pending_manual_review";
    public static final String BLOCKED = "blocked";
    public static final String PUBLISHED = "published";
    public static final String MATCHING = "matching";
    public static final String ACCEPTED = "accepted";
    public static final String IN_PROGRESS = "in_progress";
    public static final String COMPLETED = "completed";
    public static final String EVALUATED = "evaluated";
    public static final String CANCELLED = "cancelled";

    /** 合法迁移表。blocked/evaluated/cancelled 为终态，无出边。 */
    public static Set<String> allowedFrom(String status) {
        switch (status) {
            case CREATED:
                return set(AI_REVIEWING, CANCELLED);
            case AI_REVIEWING:
                return set(PUBLISHED, PENDING_REVIEW, BLOCKED, CANCELLED);
            case PENDING_REVIEW:
                return set(PUBLISHED, BLOCKED, CANCELLED);
            case PUBLISHED:
                return set(MATCHING, ACCEPTED, CANCELLED);
            case MATCHING:
                return set(ACCEPTED, PUBLISHED, CANCELLED);
            case ACCEPTED:
                return set(IN_PROGRESS, COMPLETED, CANCELLED);
            case IN_PROGRESS:
                return set(COMPLETED, CANCELLED);
            case COMPLETED:
                return set(EVALUATED);
            default:
                return java.util.Collections.emptySet();
        }
    }

    public static boolean canTransition(String from, String to) {
        return allowedFrom(from).contains(to);
    }

    private static Set<String> set(String... values) {
        return new java.util.HashSet<>(Arrays.asList(values));
    }
}
