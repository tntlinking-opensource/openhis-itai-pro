# bkg_channel_config

| 项 | 说明 |
|----|------|
| 表名 | `bkg_channel_config` |
| 域 | 预约（BKG） |
| 说明 | 预约渠道：窗口、APP、第三方等配额与通知模板 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `organization_id` | `BIGINT` | 是 |  | 机构标识；空=租户默认 |
| `channel_code` | `VARCHAR(32)` | 否 |  | 渠道编码：WINDOW / APP / WECHAT 等 |
| `channel_name` | `VARCHAR(64)` | 否 |  | 渠道名称 |
| `enabled_flag` | `BOOLEAN` | 否 | TRUE | 是否启用 |
| `quota_percent` | `INT` | 否 | 100 | 号源配额百分比（0-100） |
| `notify_template_code` | `VARCHAR(64)` | 是 |  | 通知模板编码 |
| `created_at` | `TIMESTAMPTZ` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMPTZ` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `version` | `INT` | 否 | 0 | 乐观锁版本号 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
