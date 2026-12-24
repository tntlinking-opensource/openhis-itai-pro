# cln_condition_definition

| 项 | 说明 |
|----|------|
| 表名 | `cln_condition_definition` |
| 域 | 临床（CLN） |
| 说明 | 临床 condition definition |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 22 |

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
| `source_enum` | `varchar(255)` | 否 |  | 来源枚举值 |
| `condition_code` | `varchar(255)` | 否 |  | 病情编码 |
| `name` | `varchar(255)` | 否 |  | 名称 |
| `py_str` | `varchar(255)` | 是 |  | 拼音码 |
| `wb_str` | `varchar(255)` | 是 |  | 五笔码 |
| `type_code` | `varchar(255)` | 是 |  | 类型编码 |
| `description` | `varchar(255)` | 是 |  | 描述 |
| `yb_flag` | `bool` | 是 |  | 医保标志位 |
| `yb_no` | `varchar(255)` | 是 |  | 医保编号 |
| `yb_match_flag` | `bool` | 是 |  | 医保match标志位 |
| `clinic_code` | `varchar(255)` | 是 |  | 国家临床版诊断编码（国临码） |
| `status_enum` | `varchar(255)` | 否 |  | 状态枚举值 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
