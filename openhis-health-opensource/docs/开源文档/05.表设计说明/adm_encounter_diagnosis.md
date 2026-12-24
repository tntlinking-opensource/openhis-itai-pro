# adm_encounter_diagnosis

| 项 | 说明 |
|----|------|
| 表名 | `adm_encounter_diagnosis` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 encounter diagnosis |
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
| `encounter_id` | `int8` | 否 |  | 就诊主键 |
| `condition_definition_id` | `int8` | 否 |  | 诊断目录主键（cln_condition_definition.id；不再经 cln_condition） |
| `primary_flag` | `bool` | 是 |  | 是否主诊断 |
| `rank` | `int4` | 是 |  | 排序序号 |
| `description` | `varchar(255)` | 是 |  | 诊断描述 |
| `diag_type_code` | `varchar(32)` | 是 |  | 诊断类型码（术语 code 字符串，与 ipt_dise_type_code 对齐，不做整型转换） |
| `diag_code` | `int4` | 是 |  | 诊断编码 |
| `condition_code` | `int4` | 是 |  | 病情编码 |
| `med_type` | `varchar(255)` | 是 |  | 医保或诊疗类别 |
| `highest_diag_flag` | `bool` | 是 |  | 是否最高诊断 |
| `tcm_syndrome_group` | `varchar(255)` | 是 |  | 中医证候组 |
| `tcm_flag` | `bool` | 是 |  | 是否中医诊断 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
