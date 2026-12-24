# wkf_slot

| 项 | 说明 |
|----|------|
| 表名 | `wkf_slot` |
| 域 | 工作流与供应（WKF） |
| 说明 | 号源时段（FHIR Slot 语义） |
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
| `version` | `int8` | 否 | 0 | 乐观锁版本号 |
| `organization_id` | `int8` | 否 |  | 机构标识（冗余自 Schedule） |
| `schedule_id` | `int8` | 否 |  | 所属日程标识 |
| `start_time` | `timestamptz(6)` | 否 |  | 时段开始时刻 |
| `end_time` | `timestamptz(6)` | 否 |  | 时段结束时刻 |
| `status_code` | `varchar(255)` | 否 |  | 状态码（free/busy/busy-unavailable 等） |
| `capacity` | `int4` | 否 |  | 额定容量 |
| `booked_count` | `int4` | 否 |  | 已预约计数 |
| `overbooked_flag` | `bool` | 否 |  | 超售标记 |
| `service_category_json` | `varchar(255)` | 是 |  | 服务大类快照 JSON |
| `service_type_json` | `varchar(255)` | 是 |  | 服务类型快照 JSON |
| `specialty_json` | `varchar(255)` | 是 |  | 专科快照 JSON |
| `appointment_type_json` | `varchar(255)` | 是 |  | 预约类型/场景快照 JSON |
| `comment_text` | `varchar(255)` | 是 |  | 备注 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
