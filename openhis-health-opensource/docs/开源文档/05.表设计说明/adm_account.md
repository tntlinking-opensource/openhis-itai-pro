# adm_account

| 项 | 说明 |
|----|------|
| 表名 | `adm_account` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 account |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 23 |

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
| `patient_id` | `int8` | 否 |  | 就诊账户聚合根：与单次就诊关联的分账账户（如自费/医保等） |
| `encounter_id` | `int8` | 否 |  | encounter 标识 |
| `type_code` | `varchar(255)` | 否 |  | type 代码 |
| `bus_no` | `varchar(255)` | 是 |  | 业务流水号（新建必填） |
| `name` | `varchar(255)` | 是 |  | 名称 |
| `balance` | `numeric(19,6)` | 是 |  | 余额 |
| `billing_status_enum` | `varchar(255)` | 是 |  | 结账状态（AccountBillingStatus） |
| `contract_no` | `varchar(255)` | 是 |  | contract 编号 |
| `yb_area_no` | `varchar(255)` | 是 |  | ybArea 编号 |
| `encounter_flag` | `bool` | 是 |  | encounter 标志位 |
| `insutype` | `varchar(255)` | 是 |  | 险种类型 |
| `default_flag` | `bool` | 是 |  | default 标志位 |
| `status_enum` | `varchar(255)` | 是 |  | 账户主状态（有效/无效，PublicationStatus） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
