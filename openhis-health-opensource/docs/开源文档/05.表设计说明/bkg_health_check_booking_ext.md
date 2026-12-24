# bkg_health_check_booking_ext

| 项 | 说明 |
|----|------|
| 表名 | `bkg_health_check_booking_ext` |
| 域 | 预约（BKG） |
| 说明 | 体检预约扩展：套餐快照、金额 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `appointment_id` | `BIGINT` | 否 |  | 关联预约主键 |
| `package_id` | `BIGINT` | 是 |  | 套餐主键 |
| `batch_id` | `BIGINT` | 是 |  | 团检批次主键（个检为空） |
| `package_snapshot_json` | `TEXT` | 是 |  | 下单时套餐快照 JSON |
| `estimated_amount` | `NUMERIC(12,2)` | 是 |  | 参考金额 |
| `contract_id` | `BIGINT` | 是 |  | 团检合同主键；散客可空 |
| `contract_type_code` | `VARCHAR(32)` | 是 |  | 进池合同类型编码 |
| `campus_code` | `VARCHAR(64)` | 是 |  | 校区编码；无校区模块可空 |
| `day_slot_id` | `BIGINT` | 是 |  | 占用的 bkg_hc_day_slot 主键 |
| `created_at` | `TIMESTAMPTZ` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMPTZ` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `version` | `INT` | 否 | 0 | 乐观锁版本号 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
