# adm_specimen_definition

| 项 | 说明 |
|----|------|
| 表名 | `adm_specimen_definition` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 specimen definition |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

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
| `bus_no` | `varchar(255)` | 否 |  | 样本定义聚合根（{ adm_specimen_definition}，DM-ADM-014） |
| `name` | `varchar(255)` | 否 |  | 面向临床与维护页的显示名称 |
| `py_str` | `varchar(255)` | 是 |  | 拼音检索码 |
| `wb_str` | `varchar(255)` | 是 |  | 五笔检索码 |
| `type_enum` | `varchar(255)` | 否 |  | 标本种类（存 { SpecimenType#getCode()}） |
| `status_enum` | `varchar(255)` | 否 |  | 发布状态（存 { PublicationStatus#getCode()}） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
