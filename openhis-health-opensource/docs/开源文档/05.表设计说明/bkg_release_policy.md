# bkg_release_policy

| 项 | 说明 |
|----|------|
| 表名 | `bkg_release_policy` |
| 域 | 预约（BKG） |
| 说明 | 放号策略：提前天数、时段粒度、每段容量、渠道配额 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `organization_id` | `BIGINT` | 是 |  | 机构标识；空=租户默认 |
| `policy_code` | `VARCHAR(64)` | 否 |  | 策略编码（机构内唯一） |
| `policy_name` | `VARCHAR(128)` | 否 |  | 策略名称 |
| `advance_days` | `INT` | 否 | 7 | 可预约提前天数 |
| `slot_minutes` | `INT` | 否 | 30 | 默认时段粒度（分钟） |
| `capacity_per_slot` | `INT` | 否 | 10 | 默认每时段容量 |
| `channel_quota_json` | `TEXT` | 是 |  | 渠道配额 JSON，如 {"WINDOW":60,"APP":40} |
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
