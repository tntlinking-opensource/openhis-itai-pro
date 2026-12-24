# msfx_upload_record

| 项 | 说明 |
|----|------|
| 表名 | `msfx_upload_record` |
| 域 | 码上放心 |
| 说明 | — |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 28 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |
| `bus_no` | `VARCHAR(64)` | 否 |  |  |
| `his_scene_enum` | `VARCHAR(32)` | 否 |  |  |
| `bill_type` | `VARCHAR(8)` | 否 |  |  |
| `bill_code` | `VARCHAR(128)` | 否 |  |  |
| `trigger_source_enum` | `VARCHAR(16)` | 否 |  |  |
| `upload_status_enum` | `VARCHAR(16)` | 否 |  |  |
| `top_model` | `VARCHAR(64)` | 是 |  |  |
| `deal_status` | `VARCHAR(8)` | 是 |  |  |
| `sub_process_flag` | `VARCHAR(8)` | 是 |  |  |
| `last_msg_code` | `VARCHAR(64)` | 是 |  |  |
| `last_msg_info` | `VARCHAR(1000)` | 是 |  |  |
| `poll_count` | `INTEGER` | 否 | 0 |  |
| `trace_count` | `INTEGER` | 是 |  |  |
| `supplier_ent_id` | `VARCHAR(64)` | 是 |  |  |
| `ref_ent_id` | `VARCHAR(64)` | 是 |  |  |
| `upload_at` | `TIMESTAMP` | 是 |  |  |
| `last_poll_at` | `TIMESTAMP` | 是 |  |  |
| `finished_at` | `TIMESTAMP` | 是 |  |  |
| `version` | `INTEGER` | 否 | 0 |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `created_at` | `TIMESTAMP` | 否 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
