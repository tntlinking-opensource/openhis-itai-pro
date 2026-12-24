# wkf_supply_delivery

| 项 | 说明 |
|----|------|
| 表名 | `wkf_supply_delivery` |
| 域 | 工作流与供应（WKF） |
| 说明 | 工作流 supply delivery |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 29 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `request_id` | `int8` | 是 |  | 供应发放聚合根 |
| `summary_id` | `int8` | 是 |  | summary标识 |
| `status_enum` | `varchar(255)` | 否 |  | 发放状态持久化码（如 { DispenseStatus#getCode()}，B.10.8.1） |
| `patient_id` | `int8` | 是 |  | 患者标识 |
| `type_enum` | `varchar(255)` | 否 |  | 发放类型/业务子类型持久化码（与命令及事件载荷一致，B.10.8.1） |
| `item_table` | `varchar(255)` | 是 |  | 项table |
| `item_id` | `int8` | 是 |  | 项标识 |
| `based_on_table` | `varchar(255)` | 是 |  | 依据表名 |
| `based_on_ids` | `varchar(255)` | 是 |  | 依据ID列表 |
| `unit_code` | `varchar(255)` | 是 |  | 单元编码 |
| `quantity` | `numeric(18,2)` | 是 |  | 数量 |
| `condition` | `varchar(255)` | 是 |  | 病情 |
| `lot_number` | `varchar(255)` | 是 |  | 批号 |
| `trace_no` | `varchar(50000)` | 是 |  | 追踪编号 |
| `supplier_id` | `int8` | 是 |  | 供应商标识 |
| `practitioner_id` | `int8` | 是 |  | 医护人员标识 |
| `occurrence_time` | `timestamptz(6)` | 是 |  | occurrence时间 |
| `receiver_id` | `int8` | 是 |  | receiver标识 |
| `receive_time` | `timestamptz(6)` | 是 |  | receive时间 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
