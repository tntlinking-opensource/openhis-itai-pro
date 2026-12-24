# yb_elep_prescription_snapshot

| 项 | 说明 |
|----|------|
| 表名 | `yb_elep_prescription_snapshot` |
| 域 | 医保（YB） |
| 说明 | 医保电子处方处方快照 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `prescription_id` | `BIGINT` | 否 |  | 处方标识 |
| `upload_request_json` | `TEXT` | 是 |  | 上传申请JSON |
| `upload_response_json` | `TEXT` | 是 |  | 上传responseJSON |
| `sign_response_json` | `TEXT` | 是 |  | 体征responseJSON |
| `upload_confirm_json` | `TEXT` | 是 |  | 上传confirmJSON |
| `pdf_file_path` | `VARCHAR(512)` | 是 |  | PDF文件路径 |
| `pdf_file_hash` | `VARCHAR(128)` | 是 |  | PDFfile哈希 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
