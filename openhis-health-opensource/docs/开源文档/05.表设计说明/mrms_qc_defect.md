# mrms_qc_defect

| 项 | 说明 |
|----|------|
| 表名 | `mrms_qc_defect` |
| 域 | 病案（MRMS） |
| 说明 | 病案质控缺陷 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `case_record_id` | `BIGINT` | 否 |  | 病案记录标识 |
| `rule_code` | `VARCHAR(64)` | 是 |  | 关联规则编码 |
| `defect_message` | `VARCHAR(1000)` | 否 |  | 缺陷描述 |
| `severity_code` | `VARCHAR(16)` | 否 |  | 严重级别编码 |
| `status_code` | `VARCHAR(16)` | 否 |  | 缺陷状态编码 |
| `responsible_practitioner_id` | `BIGINT` | 是 |  | 责任医护人员标识 |
| `rectified_at` | `TIMESTAMP` | 是 |  | 整改完成时间 |
| `closed_at` | `TIMESTAMP` | 是 |  | 关闭时间 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |

## 备注

数据库外键：

- `case_record_id` → `mrms_case_record.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
