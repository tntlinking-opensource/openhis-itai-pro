# cln_diagnostic_report_catalog

| 项 | 说明 |
|----|------|
| 表名 | `cln_diagnostic_report_catalog` |
| 域 | 临床（CLN） |
| 说明 | 多模块 DiagnosticReport 读侧目录 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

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
| `module_enum` | `varchar(32)` | 否 |  | 来源模块枚举 |
| `source_report_id` | `int8` | 否 |  | 源报告标识 |
| `encounter_id` | `int8` | 是 |  | 就诊标识 |
| `service_request_id` | `int8` | 是 |  | 服务请求标识 |
| `patient_id` | `int8` | 否 |  | 患者标识 |
| `status_enum` | `varchar(64)` | 否 |  | 状态枚举 |
| `published_at` | `timestamptz(6)` | 是 |  | 发布时间 |
| `title` | `varchar(512)` | 是 |  | 报告标题 |
| `category_code` | `varchar(64)` | 是 |  | 分类编码 |
| `pdf_storage_key` | `varchar(512)` | 是 |  | PDF 存储键 |
| `external_view_url` | `varchar(1024)` | 是 |  | 外部查看 URL |
| `amended_from_id` | `int8` | 是 |  | 修正来源报告标识 |
| `unique_key` | `varchar(255)` | 否 |  | 唯一键 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
