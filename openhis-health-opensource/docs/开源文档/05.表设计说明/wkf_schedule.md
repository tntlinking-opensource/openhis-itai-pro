# wkf_schedule

| 项 | 说明 |
|----|------|
| 表名 | `wkf_schedule` |
| 域 | 工作流与供应（WKF） |
| 说明 | 号源日程（FHIR Schedule 语义） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 25 |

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
| `organization_id` | `int8` | 否 |  | 机构标识 |
| `name` | `varchar(255)` | 是 |  | 日程显示名称 |
| `status_enum` | `varchar(255)` | 否 |  | 业务状态（draft/active/inactive/retired） |
| `active_flag` | `bool` | 否 |  | 启用标记 |
| `planning_horizon_start` | `timestamptz(6)` | 是 |  | 规划窗口起始时间 |
| `planning_horizon_end` | `timestamptz(6)` | 是 |  | 规划窗口结束时间 |
| `service_type_concept_json` | `varchar(255)` | 是 |  | 服务类型概念快照 JSON |
| `healthcare_service_id` | `int8` | 是 |  | 医疗服务引用 |
| `service_category_json` | `varchar(255)` | 是 |  | 服务大类快照 JSON |
| `specialty_json` | `varchar(255)` | 是 |  | 专科快照 JSON |
| `comment_markdown` | `varchar(255)` | 是 |  | 可用性说明（Markdown） |
| `substitute_practitioner_id` | `int8` | 是 |  | 替诊医师主键（顶班 B；原医师仍保留在 Actor） |
| `substitute_reason` | `varchar(255)` | 是 |  | 替诊原因说明 |
| `source_schedule_template_id` | `int8` | 是 |  | 来源 T2 日排班模板主键（模板生成时写入） |
| `slot_provision_template_id` | `int8` | 是 |  | 关联 T1 放号时段模板主键（生成或手动创建时写入） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
