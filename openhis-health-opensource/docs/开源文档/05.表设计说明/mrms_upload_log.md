# mrms_upload_log

| 项 | 说明 |
|----|------|
| 表名 | `mrms_upload_log` |
| 域 | 病案（MRMS） |
| 说明 | 4401 病案首页上传日志 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `case_record_id` | `BIGINT` | 否 |  | 病案记录标识 |
| `contract_bus_no` | `VARCHAR(64)` | 是 |  | 合约业务号 |
| `contract_id` | `BIGINT` | 是 |  | 合约标识 |
| `infno` | `VARCHAR(16)` | 否 | '4401' | 医保接口号 |
| `status_code` | `VARCHAR(32)` | 否 |  | 上传状态编码 |
| `msgid` | `VARCHAR(64)` | 是 |  | 报文 msgid |
| `request_digest` | `VARCHAR(128)` | 是 |  | 请求摘要 |
| `response_snapshot` | `TEXT` | 是 |  | 响应快照 |
| `err_msg` | `TEXT` | 是 |  | 错误信息 |
| `infcode` | `VARCHAR(16)` | 是 |  | 医保 infcode |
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
