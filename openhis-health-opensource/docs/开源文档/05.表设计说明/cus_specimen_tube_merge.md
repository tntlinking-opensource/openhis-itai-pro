# cus_specimen_tube_merge

| 项 | 说明 |
|----|------|
| 表名 | `cus_specimen_tube_merge` |
| 域 | 自定义（CUS） |
| 说明 | 标本合管配置（设备下多组；同组检验合管，不同组不合管；每组各自耗材/采血费；检验项目跨设备与跨组唯一） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `device_id` | `int8` | 否 |  | adm_device.id |
| `target_table` | `varchar(255)` | 否 |  | wkf_activity_definition 或 adm_device_definition |
| `target_id` | `int8` | 否 |  | 目标主键 |
| `quantity` | `numeric(18,2)` | 是 |  |  |
| `unit_code` | `varchar(255)` | 是 |  |  |
| `display_order` | `int4` | 是 |  |  |
| `group_no` | `int4` | 否 | 1 | 设备内合管组序号（从 1 起；展示名「组N」由应用层生成） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
