# bkg_bed_reservation_ext

| 项 | 说明 |
|----|------|
| 表名 | `bkg_bed_reservation_ext` |
| 域 | 预约（BKG） |
| 说明 | 床位预约扩展：关联 Appointment，不占用 Slot |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `appointment_id` | `BIGINT` | 否 |  | 关联预约主键（wkf_appointment_queue） |
| `location_id` | `BIGINT` | 否 |  | 床位/房间 Location 主键 |
| `patient_id` | `BIGINT` | 是 |  | 患者主键 |
| `ward_location_id` | `BIGINT` | 是 |  | 病区 Location 主键 |
| `intended_admission_date` | `DATE` | 是 |  | 拟入院日期 |
| `remark` | `VARCHAR(512)` | 是 |  | 备注 |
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
