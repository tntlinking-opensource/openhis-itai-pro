# peis_encounter_ext

| 项 | 说明 |
|----|------|
| 表名 | `peis_encounter_ext` |
| 域 | 体检（PEIS） |
| 说明 | Encounter(PE) 体检扩展（个检/团检） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `encounter_id` | `int8` | 否 |  | 就诊标识（主键） |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `org_id` | `int8` | 是 |  | 机构标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `package_activity_id` | `int8` | 是 |  | 套餐活动定义标识 |
| `package_snapshot_json` | `text` | 是 |  | 套餐快照 JSON |
| `group_flag` | `bool` | 否 | false | 是否团检 |
| `company_id` | `int8` | 是 |  | 单位标识 |
| `contract_id` | `int8` | 是 |  | 合约标识 |
| `group_batch_id` | `int8` | 是 |  | 团检批次标识 |
| `booking_appointment_id` | `int8` | 是 |  | 预约队列标识 |
| `bus_no` | `varchar(255)` | 是 |  | 业务编号 |
| `referrer_name` | `varchar(128)` | 是 |  | 本次体检推荐人 |
| `breakfast_flag` | `boolean` | 是 |  | 本次体检是否提供早餐（true有 / false无 / null未填） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
