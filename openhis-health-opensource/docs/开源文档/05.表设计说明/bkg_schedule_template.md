# bkg_schedule_template

| 项 | 说明 |
|----|------|
| 表名 | `bkg_schedule_template` |
| 域 | 预约（BKG） |
| 说明 | T2 排班日模板（07 §5.3） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `organization_id` | `BIGINT` | 是 |  | 机构/科室；空=全院 |
| `template_code` | `VARCHAR(64)` | 否 |  | 模板编码 |
| `template_name` | `VARCHAR(128)` | 否 |  | 模板名称 |
| `schedule_mode` | `VARCHAR(16)` | 否 | 'MODE-A' | 排班模式：MODE-A / MODE-B / MODE-C |
| `practitioner_id` | `BIGINT` | 是 |  | 默认医师主键（可选） |
| `location_id` | `BIGINT` | 是 |  | 默认诊室主键（可选） |
| `healthcare_service_id` | `BIGINT` | 是 |  | 号源类型主键 |
| `slot_provision_template_id` | `BIGINT` | 是 |  | 关联 T1 放号时段模板 |
| `default_release_policy_id` | `BIGINT` | 是 |  | 默认放号策略主键 |
| `effective_start` | `DATE` | 是 |  | 生效日期起 |
| `effective_end` | `DATE` | 是 |  | 生效日期止 |
| `priority` | `INT` | 否 | 0 | 匹配优先级（数值越大越优先） |
| `source_practitioner_role_id` | `BIGINT` | 是 |  | 来源岗位主键（导入追溯） |
| `enabled` | `BOOLEAN` | 否 | TRUE | 是否启用 |
| `created_at` | `TIMESTAMPTZ` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMPTZ` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `version` | `INT` | 否 | 0 | 乐观锁版本号 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
