# pacs_work_item

| 项 | 说明 |
|----|------|
| 表名 | `pacs_work_item` |
| 域 | 影像（PACS） |
| 说明 | 检查工单聚合根 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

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
| `accession_number` | `varchar(64)` | 是 |  | 检查号；登记确认后非空 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `organization_id` | `int8` | 否 |  | 登记/执行科室 |
| `status_enum` | `varchar(32)` | 否 |  | 检查执行态枚举 code |
| `modality_code` | `varchar(32)` | 是 |  | 模态码 |
| `body_site_code` | `varchar(64)` | 是 |  | 检查部位码 |
| `device_id` | `int8` | 是 |  | 执行设备标识 |
| `performer_practitioner_id` | `int8` | 是 |  | 执行人标识 |
| `scheduled_time` | `timestamptz(6)` | 是 |  | 计划检查时间 |
| `performed_time` | `timestamptz(6)` | 是 |  | 实际完成时间 |
| `has_media` | `bool` | 否 | false | 是否已有影像/关键图 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
