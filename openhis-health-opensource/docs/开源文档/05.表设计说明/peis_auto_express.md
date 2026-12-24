# peis_auto_express

| 项 | 说明 |
|----|------|
| 表名 | `peis_auto_express` |
| 域 | 体检（PEIS） |
| 说明 | PEIS 自动诊断/危急值表达式规则 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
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
| `name` | `varchar(512)` | 否 |  | 规则名称 |
| `express_script` | `text` | 否 |  | 表达式脚本 |
| `target_condition_def_id` | `int8` | 是 |  | 目标诊断定义标识 |
| `rule_type_code` | `varchar(64)` | 否 |  | 规则类型编码 |
| `status_enum` | `varchar(64)` | 否 | 'active' | 状态枚举 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
