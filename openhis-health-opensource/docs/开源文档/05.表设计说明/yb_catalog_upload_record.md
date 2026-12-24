# yb_catalog_upload_record

| 项 | 说明 |
|----|------|
| 表名 | `yb_catalog_upload_record` |
| 域 | 医保（YB） |
| 说明 | 医保 catalog upload record |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 22 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `operation` | `VARCHAR(16)` | 否 |  | 操作类型 |
| `product_table` | `VARCHAR(64)` | 否 |  | 产品表名 |
| `product_id` | `BIGINT` | 否 |  | product标识 |
| `list_type` | `VARCHAR(30)` | 否 |  | list类型 |
| `fixmedins_hilist_id` | `VARCHAR(30)` | 否 |  | fixmedinshilist标识 |
| `med_list_codg` | `VARCHAR(30)` | 否 |  | 医疗目录编码 |
| `platform_success` | `BOOLEAN` | 否 |  | platform成功 |
| `msgid` | `VARCHAR(64)` | 是 |  | 报文标识 |
| `request_snapshot` | `TEXT` | 是 |  | 申请快照 |
| `response_snapshot` | `TEXT` | 是 |  | response快照 |
| `error_msg` | `VARCHAR(512)` | 是 |  | 错误msg |
| `operator_id` | `BIGINT` | 是 |  | 操作人标识 |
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
