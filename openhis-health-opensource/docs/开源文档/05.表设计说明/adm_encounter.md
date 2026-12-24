# adm_encounter

| 项 | 说明 |
|----|------|
| 表名 | `adm_encounter` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 encounter |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 34 |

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
| `patient_id` | `int8` | 否 |  | 就诊聚合根实体 |
| `group_id` | `int8` | 是 |  | group 标识 |
| `bus_no` | `varchar(255)` | 否 |  | bus 编号 |
| `status_enum` | `varchar(255)` | 否 |  | status 枚举值 |
| `class_enum` | `varchar(255)` | 否 |  | class 枚举值 |
| `yb_class_enum` | `varchar(255)` | 是 |  | ybClass 枚举值 |
| `yb_class_text` | `varchar(255)` | 是 |  | 医保class文本 |
| `class_json` | `varchar(255)` | 是 |  | class JSON 快照 |
| `priority_enum` | `varchar(255)` | 是 |  | priority 枚举值 |
| `type_enum` | `varchar(255)` | 是 |  | type 枚举值 |
| `service_type_id` | `int8` | 是 |  | serviceType 标识 |
| `subject_status_enum` | `varchar(255)` | 是 |  | subjectStatus 枚举值 |
| `start_time` | `timestamptz(6)` | 是 |  | start 时间 |
| `end_time` | `timestamptz(6)` | 是 |  | end 时间 |
| `organization_id` | `int8` | 否 |  | organization 标识 |
| `display_order` | `int4` | 是 |  | 显示顺序 |
| `first_enum` | `varchar(255)` | 是 |  | first 枚举值 |
| `admit_source_code` | `varchar(255)` | 是 |  | admitSource 代码 |
| `in_way_code` | `varchar(255)` | 是 |  | inWay 代码 |
| `reception_time` | `timestamptz(6)` | 是 |  | reception 时间 |
| `registrar_id` | `int8` | 是 |  | registrar 标识 |
| `amb_encounter_id` | `int8` | 是 |  | ambEncounter 标识 |
| `out_way_code` | `varchar(255)` | 是 |  | outWay 代码 |
| `charge_intent` | `varchar(32)` | 是 |  | 费用性质意向：INSURANCE=医保 / SELF_PAY=自费；医生提示款台，登记时仍以费用性质合同为准 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
