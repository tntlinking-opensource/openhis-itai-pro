# cus_supplier

| 项 | 说明 |
|----|------|
| 表名 | `cus_supplier` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 supplier |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 26 |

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
| `bus_no` | `varchar(255)` | 否 |  | 业务编号 |
| `name` | `varchar(255)` | 否 |  | 名称 |
| `type_enum` | `varchar(255)` | 否 |  | 类型枚举值 |
| `credit_code` | `varchar(255)` | 否 |  | credit编码 |
| `legal_representative` | `varchar(255)` | 是 |  | 法定代表人 |
| `address` | `varchar(255)` | 是 |  | 地址 |
| `py_str` | `varchar(255)` | 否 |  | 拼音码 |
| `wb_str` | `varchar(255)` | 否 |  | 五笔码 |
| `phone` | `varchar(255)` | 是 |  | 电话 |
| `email` | `varchar(255)` | 是 |  | 邮箱 |
| `bank_name` | `varchar(255)` | 是 |  | bank名称 |
| `bank_account` | `varchar(255)` | 是 |  | bank账户 |
| `org_id` | `int8` | 否 |  | 机构标识 |
| `display_order` | `int4` | 是 |  | 显示顺序 |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举值 |
| `note` | `varchar(255)` | 是 |  | 备注说明 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
