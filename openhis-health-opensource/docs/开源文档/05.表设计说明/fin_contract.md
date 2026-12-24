# fin_contract

| 项 | 说明 |
|----|------|
| 表名 | `fin_contract` |
| 域 | 财务（FIN） |
| 说明 | 财务 contract |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 32 |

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
| `bus_no` | `varchar(255)` | 否 |  | 费用性质聚合根 |
| `name` | `varchar(255)` | 否 |  | 名称 |
| `category_enum` | `varchar(255)` | 否 |  | category枚举值 |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举值 |
| `active_flag` | `bool` | 否 |  | 是否启用 |
| `org_id` | `int8` | 是 |  | 机构标识 |
| `yb_flag` | `bool` | 是 |  | 医保标志位 |
| `display_order` | `int4` | 是 |  | 显示顺序 |
| `adm_vs` | `varchar(255)` | 是 |  | 院内/历史字段；CHS 统筹区划读 chs-contract.{bus_no}.adm_vs |
| `py_str` | `varchar(255)` | 是 |  | 拼音码 |
| `wb_str` | `varchar(255)` | 是 |  | 五笔码 |
| `client_id` | `varchar(255)` | 是 |  | 客户端标识 |
| `client_secret` | `varchar(255)` | 是 |  | 客户端secret |
| `username` | `varchar(255)` | 是 |  | 用户名 |
| `password` | `varchar(255)` | 是 |  | 密码 |
| `cli_prv_key` | `varchar(255)` | 是 |  | 客户端私钥 |
| `cli_pub_key` | `varchar(255)` | 是 |  | cli公钥key |
| `server_pub_key` | `varchar(255)` | 是 |  | server公钥key |
| `scope` | `varchar(255)` | 是 |  | 授权范围 |
| `grant_type` | `varchar(255)` | 是 |  | 授权类型 |
| `fixmedins_code` | `varchar(255)` | 是 |  | 院内/历史字段；CHS 定点机构编码读 chs-contract.{bus_no}.fixmedins_code |
| `fixmedins_name` | `varchar(255)` | 是 |  | fixmedins名称 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
