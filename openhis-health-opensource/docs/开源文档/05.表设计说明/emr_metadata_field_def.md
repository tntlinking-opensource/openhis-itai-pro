# emr_metadata_field_def

| 项 | 说明 |
|----|------|
| 表名 | `emr_metadata_field_def` |
| 域 | 电子病历（EMR） |
| 说明 | 电子病历 metadata field def |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 22 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `field_key` | `VARCHAR(64)` | 否 |  | 字段key |
| `label` | `VARCHAR(128)` | 否 |  | 显示标签 |
| `data_type` | `VARCHAR(16)` | 否 | 'string' | data类型 |
| `editable_default` | `BOOLEAN` | 否 | TRUE | 默认可编辑 |
| `value_source` | `VARCHAR(32)` | 否 |  | value来源 |
| `source_path` | `VARCHAR(256)` | 是 |  | 来源path |
| `source_config` | `TEXT` | 是 |  | 来源config |
| `default_value` | `VARCHAR(512)` | 是 |  | 默认值 |
| `mask_rule` | `VARCHAR(32)` | 否 | 'NONE' | 脱敏规则 |
| `format_pattern` | `VARCHAR(64)` | 是 |  | 格式模式 |
| `sort_order` | `INT` | 否 | 0 | 排序号 |
| `is_enabled` | `BOOLEAN` | 否 | TRUE | 是否启用 |
| `remark` | `VARCHAR(512)` | 是 |  | 备注 |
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
