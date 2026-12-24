# dia_vital_sign

| 项 | 说明 |
|----|------|
| 表名 | `dia_vital_sign` |
| 域 | 诊断与体征 |
| 说明 | 生命体征/护理测量单据主表（DM-DIA-002 v2.1） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `recorded_at` | `timestamptz(6)` | 否 |  | 记录时间 |
| `type_enum` | `varchar(50)` | 否 |  | 单据类型：TEMPERATURE_SHEET / NURSING_RECORD |
| `bus_no` | `varchar(100)` | 否 |  | 业务单号，租户内唯一 |
| `location_id` | `int8` | 是 |  | 位置/科室标识 |
| `baby_no` | `int4` | 是 |  | 婴儿编号 |
| `recorder_id` | `int8` | 是 |  | 记录人标识 |
| `remark` | `varchar(500)` | 是 |  | 备注 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
