# bkg_registration_policy

| 项 | 说明 |
|----|------|
| 表名 | `bkg_registration_policy` |
| 域 | 预约（BKG） |
| 说明 | 挂号衔接策略：现场取号、取消处置、医师变更等 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `organization_id` | `BIGINT` | 是 |  | 机构标识；空=租户默认 |
| `walk_in_slot_mode` | `VARCHAR(32)` | 否 | 'WALK_IN_WITH_SLOT' | 现场取号模式：WALK_IN_WITH_SLOT（默认）/ APPOINTMENT_FIRST / WALK_IN_NO_SLOT |
| `auto_check_in_on_register` | `BOOLEAN` | 否 | FALSE | 挂号时是否自动签到 |
| `on_cancel_policy` | `VARCHAR(32)` | 否 | 'RELEASE_SLOT_ONLY' | 取消预约处置：RELEASE_SLOT_ONLY / KEEP_SLOT 等 |
| `allow_edit_practitioner_from_appointment` | `BOOLEAN` | 否 | FALSE | 是否允许从预约修改接诊医师 |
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
