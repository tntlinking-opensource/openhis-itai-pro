# bkg_group_checkup_roster

| 项 | 说明 |
|----|------|
| 表名 | `bkg_group_checkup_roster` |
| 域 | 预约（BKG） |
| 说明 | 团检人员名单及预约状态 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `batch_id` | `BIGINT` | 否 |  | 所属批次主键 |
| `patient_id` | `BIGINT` | 是 |  | 患者主键（建档后回填） |
| `full_name` | `VARCHAR(64)` | 否 |  | 姓名 |
| `id_card_no` | `VARCHAR(32)` | 是 |  | 身份证号 |
| `student_no` | `VARCHAR(32)` | 是 |  | 学号/工号 |
| `mobile_phone` | `VARCHAR(32)` | 是 |  | 手机号 |
| `appointment_id` | `BIGINT` | 是 |  | 关联预约主键 |
| `booking_status_code` | `VARCHAR(32)` | 否 | 'PENDING' | 预约状态：PENDING / BOOKED / CANCELLED 等 |
| `import_status_code` | `VARCHAR(32)` | 否 | 'IMPORTED' | 导入状态 |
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
