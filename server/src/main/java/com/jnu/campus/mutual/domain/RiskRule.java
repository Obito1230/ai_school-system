package com.jnu.campus.mutual.domain;

import lombok.Data;

@Data
public class RiskRule {
    private long id;
    private String dimension;
    private String condition;
    private String level;
    private String action;
    private String officialChannelRef;
    private int version;
    private String updatedBy;
    private String adjustReason;
    private String createdAt;
    private String updatedAt;
}
