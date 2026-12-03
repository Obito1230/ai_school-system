-- 校园互助平台 · SQLite 表结构（与旧版 SQLAlchemy 模型保持字段一致，新增两张平台自有表）
-- 全部 IF NOT EXISTS：可安全作用在已有 data/app.db 上

CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    username VARCHAR(64) NOT NULL UNIQUE,
    password_hash VARCHAR(256) NOT NULL,
    real_name VARCHAR(64) NOT NULL DEFAULT '',
    role VARCHAR(16) NOT NULL DEFAULT 'student',
    tenant_id VARCHAR(64) NOT NULL DEFAULT 'default',
    credit_score INTEGER NOT NULL DEFAULT 100,
    is_active BOOLEAN NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_users_tenant ON users(tenant_id);

CREATE TABLE IF NOT EXISTS risk_rules (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    dimension VARCHAR(32) NOT NULL,
    condition VARCHAR(128) NOT NULL,
    level VARCHAR(4) NOT NULL,
    action VARCHAR(32) NOT NULL,
    official_channel_ref VARCHAR(256) NOT NULL DEFAULT '',
    version INTEGER NOT NULL DEFAULT 1,
    updated_by VARCHAR(64) NOT NULL DEFAULT '',
    adjust_reason VARCHAR(256) NOT NULL DEFAULT '',
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS work_orders (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_no VARCHAR(32) NOT NULL UNIQUE,
    tenant_id VARCHAR(64) NOT NULL DEFAULT 'default',
    requester_id INTEGER NOT NULL,
    title VARCHAR(128) NOT NULL DEFAULT '',
    transcript TEXT NOT NULL DEFAULT '',
    asr_confidence FLOAT NOT NULL DEFAULT 0,
    task_type VARCHAR(32) NOT NULL DEFAULT '其他',
    urgency VARCHAR(16) NOT NULL DEFAULT '普通',
    location VARCHAR(128) NOT NULL DEFAULT '',
    time_slot VARCHAR(64) NOT NULL DEFAULT '',
    description TEXT NOT NULL DEFAULT '',
    parse_confidence FLOAT NOT NULL DEFAULT 0,
    risk_level VARCHAR(4) NOT NULL DEFAULT '',
    risk_confidence FLOAT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'created',
    is_official BOOLEAN NOT NULL DEFAULT 0,
    blocked_reason TEXT NOT NULL DEFAULT '',
    blocked_at DATETIME,
    blocked_by VARCHAR(128) NOT NULL DEFAULT '',
    official_channel_ref VARCHAR(256) NOT NULL DEFAULT '',
    review_record JSON,
    volunteer_id INTEGER,
    completion_proof TEXT NOT NULL DEFAULT '',
    rating JSON,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_orders_status ON work_orders(status);
CREATE INDEX IF NOT EXISTS ix_orders_tenant ON work_orders(tenant_id);
CREATE INDEX IF NOT EXISTS ix_orders_requester ON work_orders(requester_id);

CREATE TABLE IF NOT EXISTS credit_rules (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    rule_code VARCHAR(64) NOT NULL UNIQUE,
    event VARCHAR(32) NOT NULL,
    condition VARCHAR(64) NOT NULL DEFAULT '守约',
    delta INTEGER NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT 1,
    version INTEGER NOT NULL DEFAULT 1,
    updated_by VARCHAR(64) NOT NULL DEFAULT '',
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS credit_ledger (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    order_id INTEGER,
    event VARCHAR(32) NOT NULL,
    rule_id INTEGER,
    rule_version INTEGER,
    delta INTEGER NOT NULL,
    remark VARCHAR(256) NOT NULL DEFAULT '',
    operator VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_ledger_user ON credit_ledger(user_id);

CREATE TABLE IF NOT EXISTS audit_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    action VARCHAR(64) NOT NULL,
    target VARCHAR(128) NOT NULL DEFAULT '',
    detail JSON,
    operator VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_audit_action ON audit_logs(action);

-- 平台运行配置（AI 接入参数、匹配权重等），支持管理端在线保存，免改环境变量重启
CREATE TABLE IF NOT EXISTS app_configs (
    config_key VARCHAR(64) PRIMARY KEY,
    config_value TEXT NOT NULL DEFAULT '',
    updated_by VARCHAR(64) NOT NULL DEFAULT '',
    updated_at DATETIME NOT NULL
);

-- AI 调用留痕：每一次上游调用都记录结果，让"降级"可被看见、可被统计
CREATE TABLE IF NOT EXISTS ai_call_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    scene VARCHAR(32) NOT NULL,
    ok INTEGER NOT NULL,
    http_status INTEGER,
    latency_ms INTEGER NOT NULL DEFAULT 0,
    model VARCHAR(64) NOT NULL DEFAULT '',
    error_code VARCHAR(64) NOT NULL DEFAULT '',
    error_message VARCHAR(512) NOT NULL DEFAULT '',
    operator VARCHAR(64) NOT NULL DEFAULT '',
    created_at DATETIME NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_ai_logs_created ON ai_call_logs(created_at);
