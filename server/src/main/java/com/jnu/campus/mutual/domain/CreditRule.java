package com.jnu.campus.mutual.domain;

import lombok.Data;

@Data
public class CreditRule {
    private long id;
    private String ruleCode;
    private String event;
    private String condition;
    private int delta;
    private boolean enabled;
    private int version;
    private String updatedBy;
    private String createdAt;
    private String updatedAt;
}
