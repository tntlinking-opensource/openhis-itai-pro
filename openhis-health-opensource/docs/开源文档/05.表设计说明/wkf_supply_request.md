# wkf_supply_request

| 项 | 说明 |
|----|------|
| 表名 | `wkf_supply_request` |
| 域 | 工作流与供应（WKF） |
| 说明 | 工作流 supply request |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 47 |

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
| `bus_no` | `varchar(255)` | 否 |  | 供应请求聚合根（同表多行：同一 { bus_no} 聚合多行明细，共享审批状态） |
| `original_bus_no` | `varchar(255)` | 是 |  | 来源业务单号（如进货关联订货）；可空 |
| `type_enum` | `varchar(255)` | 否 |  | 供应类型持久化码（{ SupplyType#getCode()}，B.10.8.1） |
| `status_enum` | `varchar(255)` | 否 |  | 供应状态持久化码（{ SupplyStatus#getCode()}，B.10.8.1） |
| `intent_enum` | `varchar(255)` | 是 |  | intent枚举值 |
| `category_enum` | `varchar(255)` | 否 |  | 供应类别持久化码（与 SupplyCategory 对齐，B.10.8.1） |
| `priority_enum` | `varchar(255)` | 是 |  | priority枚举值 |
| `summary_id` | `int8` | 是 |  | summary标识 |
| `deliver_id` | `int8` | 是 |  | deliver标识 |
| `patient_id` | `int8` | 是 |  | 患者标识 |
| `item_table` | `varchar(255)` | 否 |  | 项table |
| `item_quantity` | `numeric(18,2)` | 否 |  | 行数量：入出库等为执行数量（拆零、正数）；盘点/损益等为盈亏数量（拆零，可正可负可零） |
| `total_quantity` | `numeric(18,2)` | 是 |  | 合计/实盘数量：盘点场景存实盘数量（拆零、≥0）；其它单据按业务口径使用 |
| `item_id` | `int8` | 否 |  | 项标识 |
| `unit_code` | `varchar(255)` | 否 |  | 单元编码 |
| `occurrence_time` | `timestamptz(6)` | 是 |  | occurrence时间 |
| `practitioner_id` | `int8` | 是 |  | 医护人员标识 |
| `supplier_id` | `int8` | 是 |  | 供应商标识 |
| `reason` | `varchar(255)` | 是 |  | 原因 |
| `source_type_enum` | `varchar(255)` | 是 |  | 单库房单据为空；双端点单据必填（出方） |
| `source_location_id` | `int8` | 是 |  | 单库房单据为空；双端点单据必填（出方） |
| `purpose_type_enum` | `varchar(255)` | 是 |  | 单库房单据必填；双端点单据必填 |
| `purpose_location_id` | `int8` | 是 |  | 单库房就是目的；双端点为进方 |
| `approver_id` | `int8` | 是 |  | approver标识 |
| `approval_time` | `timestamptz(6)` | 是 |  | approval时间 |
| `applicant_id` | `int8` | 否 |  | applicant标识 |
| `apply_time` | `timestamptz(6)` | 是 |  | 提交审批时的申请时刻；草稿阶段可为空，提交时由服务端写入当前时间 |
| `start_time` | `timestamptz(6)` | 是 |  | 效期区间起点（与 { end_time} 成对；可空表示未维护） |
| `end_time` | `timestamptz(6)` | 是 |  | 效期区间止点（入库入账时可用于库存项有效期等编排） |
| `lot_number` | `varchar(255)` | 是 |  | 批号 |
| `trace_no` | `varchar(50000)` | 是 |  | 追踪编号 |
| `price` | `numeric(19,6)` | 是 |  | 价格 |
| `total_price` | `numeric(19,6)` | 是 |  | 合计价格 |
| `remake` | `varchar(255)` | 是 |  | 备注 |
| `profit_loss_price` | `numeric(19, 6)` | 是 |  | 盘点盈亏金额；盘盈为正、盘亏为负；非盘点类型可空 |
| `invoice_no` | `varchar(255)` | 是 | '0' | 采购发票号（进销存 3503/3504 purc_invo_no；未填默认 0；同号多行共享） |
| `consuming_organization_id` | `int8` | 是 |  | 领用科室（行政 Organization.id）；DEPT_ISSUE 客户端选择落库；DEPT_ISSUE_RETURN 自源领用单带出；历史单可空 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
