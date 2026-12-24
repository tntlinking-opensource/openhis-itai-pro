# yb_invoke_log

| 项 | 说明 |
|----|------|
| 表名 | `yb_invoke_log` |
| 域 | 医保（YB） |
| 说明 | 医保平台网关调用日志 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_id` | `BIGINT` | 是 |  | 合同标识 |
| `contract_bus_no` | `VARCHAR(64)` | 是 |  | 合同bus编号 |
| `infno` | `VARCHAR(16)` | 否 |  | 交易编号 |
| `msgid` | `VARCHAR(64)` | 是 |  | 发送方报文ID |
| `encounter_id` | `BIGINT` | 是 |  | 就诊标识 |
| `payment_draft_id` | `BIGINT` | 是 |  | 支付draft标识 |
| `chrg_bchno` | `VARCHAR(30)` | 是 |  | 收费批次号 |
| `pre_settle_id` | `BIGINT` | 是 |  | 预结算标识 |
| `settlement_record_id` | `BIGINT` | 是 |  | 结算记录标识 |
| `infcode` | `VARCHAR(8)` | 是 |  | 平台返回码 |
| `duration_ms` | `INT` | 是 |  | 调用耗时毫秒 |
| `request_json` | `TEXT` | 是 |  | 请求JSON |
| `response_json` | `TEXT` | 是 |  | 响应JSON |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `infname` | `VARCHAR(128)` | 是 |  |  |
| `err_msg` | `VARCHAR(512)` | 是 |  |  |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
