# yb_inv_upload

| 项 | 说明 |
|----|------|
| 表名 | `yb_inv_upload` |
| 域 | 医保（YB） |
| 说明 | 医保 inv upload |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 27 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `contract_bus_no` | `VARCHAR(32)` | 否 |  | 合同bus编号 |
| `infno` | `VARCHAR(8)` | 否 |  | 接口编号 |
| `inv_data_type` | `VARCHAR(4)` | 是 |  | 库存data类型 |
| `fixmedins_bchno` | `VARCHAR(30)` | 否 |  | fixmedins批次号 |
| `med_list_codg` | `VARCHAR(50)` | 是 |  | 医疗目录编码 |
| `source_type` | `VARCHAR(32)` | 否 |  | 来源类型 |
| `source_id` | `BIGINT` | 是 |  | 来源标识 |
| `source_line_id` | `BIGINT` | 是 |  | 来源line标识 |
| `upload_status` | `VARCHAR(16)` | 否 |  | 上传状态 |
| `platform_ret_rslt` | `VARCHAR(8)` | 是 |  | 平台返回结果 |
| `platform_msg` | `VARCHAR(2000)` | 是 |  | 平台消息 |
| `msgid` | `VARCHAR(64)` | 是 |  | 报文标识 |
| `request_json` | `TEXT` | 是 |  | 申请JSON |
| `response_json` | `TEXT` | 是 |  | 响应JSON |
| `retry_count` | `INT` | 否 | 0 | 重试次数 |
| `next_retry_at` | `TIMESTAMP` | 是 |  | nextretry时间 |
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
