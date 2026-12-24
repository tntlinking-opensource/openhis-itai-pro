# einv_boss_document

| 项 | 说明 |
|----|------|
| 表名 | `einv_boss_document` |
| 域 | 电子票据 |
| 说明 | einvBoss文档 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 38 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `invoice_id` | `BIGINT` | 否 |  | 关联 health 票据；拆票时主票与续票共享同一 invoice_id |
| `payment_id` | `BIGINT` | 否 |  | 支付标识 |
| `issue_kind` | `VARCHAR(10)` | 否 |  | 开具类型 |
| `bus_no` | `VARCHAR(50)` | 否 |  | 业务流水号（主票=health.bus_no；续票=bus_no-2…；未删除唯一） |
| `bus_type` | `VARCHAR(10)` | 否 |  | bus类型 |
| `total_amt` | `DECIMAL(14,2)` | 否 |  | 合计amt |
| `payment_amt` | `DECIMAL(14,2)` | 否 |  | 支付amt |
| `amount_status` | `VARCHAR(20)` | 否 | 'MATCH' | 金额状态 |
| `boss_bill_no` | `VARCHAR(50)` | 是 |  | Bossbill编号 |
| `boss_batch_code` | `VARCHAR(50)` | 是 |  | Bossbatch编码 |
| `random` | `VARCHAR(50)` | 是 |  | 随机数 |
| `picture_url` | `VARCHAR(500)` | 是 |  | 图片地址 |
| `picture_net_url` | `VARCHAR(500)` | 是 |  | 图片外网地址 |
| `bill_qr_code` | `TEXT` | 是 |  | billqr编码 |
| `payload_json` | `TEXT` | 是 |  | 载荷JSON |
| `platform_profile` | `VARCHAR(50)` | 否 |  | 平台配置 |
| `payer_name` | `VARCHAR(100)` | 是 |  |  |
| `payer_phone` | `VARCHAR(20)` | 是 |  |  |
| `payer_id_card` | `VARCHAR(30)` | 是 |  |  |
| `payer_type` | `VARCHAR(1)` | 是 |  |  |
| `payer_sex` | `VARCHAR(4)` | 是 |  |  |
| `payer_age` | `VARCHAR(10)` | 是 |  |  |
| `remark` | `VARCHAR(200)` | 是 |  |  |
| `operator_name` | `VARCHAR(50)` | 是 |  |  |
| `write_off_status` | `VARCHAR(20)` | 是 |  | 冲红状态 SUCCESS/FAILED/SKIPPED/PROCESSING |
| `write_off_bill_no` | `VARCHAR(50)` | 是 |  | 博思红票号码 |
| `write_off_batch_code` | `VARCHAR(50)` | 是 |  | 博思红票批次号 |
| `write_off_at` | `TIMESTAMP` | 是 |  | 冲红完成时间 |
| `write_off_message` | `VARCHAR(500)` | 是 |  | 冲红失败原因或博思返回摘要 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
