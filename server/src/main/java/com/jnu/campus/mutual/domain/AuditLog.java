package com.jnu.campus.mutual.domain;

import lombok.Data;

@Data
public class AuditLog {
    private long id;
    private String action;
    private String target;
    private String detailJson;
    private String operator;
    private String createdAt;
}
