package com.jnu.campus.mutual.service;

import lombok.Data;

/** 语义解析结果（槽位）。 */
@Data
public class IntentResult {
    private String taskType = "其他";
    private String urgency = "普通";
    private String location = "";
    private String timeSlot = "";
    private String description = "";
    private double confidence = 0.8;
}
