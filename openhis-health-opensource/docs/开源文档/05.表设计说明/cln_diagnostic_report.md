# cln_diagnostic_report

| 项 | 说明 |
|----|------|
| 表名 | `cln_diagnostic_report` |
| 域 | 临床（CLN） |
| 说明 | PEIS/临床总检 DiagnosticReport 事实（非 LIS/PACS 报告） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `org_id` | `int8` | 是 |  | 机构标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `status_enum` | `varchar(64)` | 否 | 'preliminary' | 状态枚举 |
| `summary_text` | `text` | 是 |  | 摘要文本 |
| `conclusion_text` | `text` | 是 |  | 结论文本 |
| `result_refs_json` | `text` | 是 |  | 结果引用 JSON |
| `pdf_storage_key` | `varchar(512)` | 是 |  | PDF 存储键 |
| `finalized_at` | `timestamptz(6)` | 是 |  | 定稿时间 |
| `finalized_by` | `int8` | 是 |  | 定稿人标识 |
| `print_count` | `int4` | 是 |  | 打印次数 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
