# mrms_qc_run

| 项 | 说明 |
|----|------|
| 表名 | `mrms_qc_run` |
| 域 | 病案（MRMS） |
| 说明 | 病案质控执行批次 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `case_record_id` | `BIGINT` | 否 |  | 病案记录标识 |
| `trigger_code` | `VARCHAR(32)` | 否 |  | 触发方式编码 |
| `defect_open_count` | `INTEGER` | 否 | 0 | 未关闭缺陷数 |
| `defect_warn_count` | `INTEGER` | 否 | 0 | 警告级缺陷数 |
| `passed` | `BOOLEAN` | 否 |  | 是否通过 |
| `finished_at` | `TIMESTAMP` | 否 |  | 执行完成时间 |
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
