package com.jnu.campus.mutual.domain;

import lombok.Data;

/**
 * 工单（对应原 work_orders 表）。JSON 列以原始字符串保留，输出时再解析，
 * 避免历史数据格式差异（review_record 旧版是对象、新版是数组）导致反序列化失败。
 */
@Data
public class WorkOrder {
    private long id;
    private String workOrderNo;
    private String tenantId;
    private long requesterId;
    private String title;
    private String transcript;
    private double asrConfidence;
    private String taskType;
    private String urgency;
    private String location;
    private String timeSlot;
    private String description;
    private double parseConfidence;
    private String riskLevel;
    private double riskConfidence;
    private String status;
    private boolean official;
    private String blockedReason;
    private String blockedAt;
    private String blockedBy;
    private String officialChannelRef;
    private String reviewRecordJson;
    private Long volunteerId;
    private String completionProof;
    private String ratingJson;
    private String createdAt;
    private String updatedAt;
}
