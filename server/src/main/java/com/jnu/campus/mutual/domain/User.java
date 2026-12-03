package com.jnu.campus.mutual.domain;

import lombok.Data;

@Data
public class User {
    private long id;
    private String username;
    private String passwordHash;
    private String realName;
    private String role;
    private String tenantId;
    private int creditScore;
    private boolean active;
    private String createdAt;
    private String updatedAt;
}
