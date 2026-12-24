# bkg_schedule_change_policy

| 项 | 说明 |
|----|------|
| 表名 | `bkg_schedule_change_policy` |
| 域 | 预约（BKG） |
| 说明 | 停诊与预约处置院点策略（07 §4.2） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `organization_id` | `BIGINT` | 是 |  | 机构标识；空=租户默认 |
| `on_practitioner_stop_mode` | `VARCHAR(32)` | 否 | 'MANUAL' | 停诊默认处置：TRANSFER / RESCHEDULE / CANCEL / MANUAL |
| `transfer_match_rule` | `VARCHAR(32)` | 否 | 'SAME_SERVICE_SAME_SLOT' | 转交匹配规则 |
| `transfer_require_same_service` | `BOOLEAN` | 否 | TRUE | 转交是否要求同号源类型 |
| `transfer_allow_cross_practitioner` | `BOOLEAN` | 否 | TRUE | 是否允许跨医师转交 |
| `transfer_patient_confirm_mode` | `VARCHAR(32)` | 否 | 'NONE' | 转交患者确认：NONE / SMS_CONFIRM / WINDOW_CONFIRM |
| `block_deactivate_if_unhandled` | `BOOLEAN` | 否 | TRUE | 存在未处置预约时禁止完成停诊 |
| `notify_on_transfer` | `BOOLEAN` | 否 | TRUE | 转交后是否通知患者 |
| `notify_on_cancel_stop` | `BOOLEAN` | 否 | TRUE | 停诊取消预约时是否通知 |
| `freeze_source_slot_on_preview` | `BOOLEAN` | 否 | TRUE | 停诊预览后冻结源号源，防并发新约 |
| `freeze_ttl_minutes` | `INT` | 否 | 15 | 冻结超时分钟数（TTL 自动释放） |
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
