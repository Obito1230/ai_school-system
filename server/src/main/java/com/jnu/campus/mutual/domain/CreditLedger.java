package com.jnu.campus.mutual.domain;

import lombok.Data;

@Data
public class CreditLedger {
    private long id;
    private long userId;
    private Long orderId;
    private String event;
    private Long ruleId;
    private Integer ruleVersion;
    private int delta;
    private String remark;
    private String operator;
    private String createdAt;
}
