# cln_procedure_definition

| 项 | 说明 |
|----|------|
| 表名 | `cln_procedure_definition` |
| 域 | 临床（CLN） |
| 说明 | 手术操作定义目录（国临/医保对照） |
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
| `source_enum` | `varchar(255)` | 否 |  | 目录来源分类 |
| `procedure_code` | `varchar(255)` | 否 |  | 手术操作编码 |
| `name` | `varchar(255)` | 否 |  | 名称 |
| `py_str` | `varchar(255)` | 是 |  | 拼音码 |
| `wb_str` | `varchar(255)` | 是 |  | 五笔码 |
| `type_code` | `varchar(255)` | 是 |  | 类别/类型编码 |
| `description` | `varchar(255)` | 是 |  | 描述 |
| `yb_flag` | `bool` | 是 |  | 医保标志位 |
| `yb_no` | `varchar(255)` | 是 |  | 医保手术操作编码 |
| `yb_match_flag` | `bool` | 是 |  | 医保对码标记 |
| `clinic_code` | `varchar(255)` | 是 |  | 国家临床版手术编码（国临码） |
| `status_enum` | `varchar(255)` | 否 |  | 发布状态 |
| `activity_definition_id` | `int8` | 是 |  | 挂靠诊疗项目定义主键（wkf_activity_definition.id）；国临选品→计费 AD；开立/首页经 AD 反查 PD，可空 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
