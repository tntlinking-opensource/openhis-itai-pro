-- 活跃登录会话白名单（按 loginSessionId）：退出可立刻作废；落库后进程重启不丢
-- 版本接存量高水位；不建 FK（部分存量库 zxplat_users 无可用唯一约束）
CREATE TABLE IF NOT EXISTS zxplat_active_login_session (
    login_session_id   VARCHAR(64)  PRIMARY KEY,
    user_id            BIGINT       NOT NULL,
    expire_at_epoch_ms BIGINT       NOT NULL,
    updated_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_zxplat_active_login_session_user
    ON zxplat_active_login_session(user_id);

CREATE INDEX IF NOT EXISTS idx_zxplat_active_login_session_expire
    ON zxplat_active_login_session(expire_at_epoch_ms);

COMMENT ON TABLE zxplat_active_login_session IS 'JWT loginSessionId 活跃会话白名单（跨重启）';
COMMENT ON COLUMN zxplat_active_login_session.login_session_id IS 'JWT 会话实例 id';
COMMENT ON COLUMN zxplat_active_login_session.user_id IS '用户主键';
COMMENT ON COLUMN zxplat_active_login_session.expire_at_epoch_ms IS '过期时刻 epoch ms（通常对齐 Refresh 有效期）';
COMMENT ON COLUMN zxplat_active_login_session.updated_at IS '最后写入/续期时间';