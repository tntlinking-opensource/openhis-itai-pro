# emr_template

| 项 | 说明 |
|----|------|
| 表名 | `emr_template` |
| 域 | 电子病历（EMR） |
| 说明 | 电子病历 template |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 20 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `name` | `VARCHAR(128)` | 是 |  | 电子病历模板实体 |
| `code` | `VARCHAR(64)` | 是 |  | 模板编码，唯一 |
| `document_type_code` | `VARCHAR(32)` | 是 |  | 关联文书类型编码 |
| `organization_id` | `BIGINT` | 是 |  | 适用科室 ID（organizationId）；scope_level=DEPARTMENT 时必填 |
| `encounter_class_enum` | `INTEGER` | 是 |  | 适用就诊类型（遗留整型字段，新数据请用 encounter_class_code） |
| `encounter_type_enum` | `INTEGER` | 是 |  | 适用就诊子类型（Encounter.typeEnum 等），如普通门诊/专家门诊等 |
| `content` | `TEXT` | 是 |  | 模板内容 JSON |
| `is_enabled` | `BOOLEAN` | 否 | TRUE | 是否启用 |
| `scope_level` | `VARCHAR(16)` | 否 | 'HOSPITAL' | 使用范围：PERSONAL / DEPARTMENT / HOSPITAL |
| `owner_practitioner_id` | `BIGINT` | 是 |  | 个人模板所有者（医务人员 ID）；scope_level=PERSONAL 时必填 |
| `encounter_class_code` | `VARCHAR(16)` | 是 |  | 适用就诊类别（与 health EncounterClass.code 一致）：AMB / IMP / OBSENC 等 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
