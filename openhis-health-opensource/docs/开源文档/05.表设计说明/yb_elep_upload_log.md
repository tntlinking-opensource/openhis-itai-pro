# yb_elep_upload_log

| 项 | 说明 |
|----|------|
| 表名 | `yb_elep_upload_log` |
| 域 | 医保（YB） |
| 说明 | 医保电子处方上传日志 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `prescription_id` | `BIGINT` | 否 |  | 处方标识 |
| `op_code` | `VARCHAR(16)` | 否 |  | op编码 |
| `request_json` | `TEXT` | 是 |  | 申请JSON |
| `response_json` | `TEXT` | 是 |  | 响应JSON |
| `success` | `BOOLEAN` | 否 | FALSE | 成功 |
| `error_message` | `VARCHAR(1024)` | 是 |  | 错误消息 |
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
