# bkg_waitlist_entry

| 项 | 说明 |
|----|------|
| 表名 | `bkg_waitlist_entry` |
| 域 | 预约（BKG） |
| 说明 | 号源候补队列：满号时不占 slot，释放后按序号提升 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `organization_id` | `BIGINT` | 否 |  | 机构标识 |
| `patient_id` | `BIGINT` | 否 |  | 患者主键 |
| `slot_id` | `BIGINT` | 否 |  | 候补号源主键 |
| `schedule_id` | `BIGINT` | 否 |  | 所属日程主键 |
| `queue_position` | `INT` | 否 |  | 同 slot 下排队序号，从 1 递增 |
| `status` | `VARCHAR(32)` | 否 | 'WAITING' | 状态 |
| `promoted_appointment_id` | `BIGINT` | 是 |  | 提升为正式预约后关联 appointmentId |
| `cancel_reason` | `VARCHAR(255)` | 是 |  | 取消原因 |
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
