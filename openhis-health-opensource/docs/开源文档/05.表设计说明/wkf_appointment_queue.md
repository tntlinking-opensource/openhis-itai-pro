# wkf_appointment_queue

| 项 | 说明 |
|----|------|
| 表名 | `wkf_appointment_queue` |
| 域 | 工作流与供应（WKF） |
| 说明 | 预约与候诊队列（FHIR Appointment 语义） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 37 |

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
| `appointment_kind` | `varchar(255)` | 否 |  | 预约分类（OUTPATIENT_BOOKING / CHECK_IN_ONLY 等） |
| `bus_no` | `varchar(255)` | 是 |  | 业务号 |
| `patient_id` | `int8` | 是 |  | 患者标识 |
| `encounter_id` | `int8` | 是 |  | 就诊标识 |
| `organization_id` | `int8` | 否 |  | 机构标识 |
| `destination_location_id` | `int8` | 是 |  | 去向诊室/地点标识 |
| `triage_level` | `varchar(255)` | 是 |  | 分诊等级（文本） |
| `triage_priority_code` | `varchar(255)` | 是 |  | 分诊优先级编码 |
| `triage_time` | `timestamptz(6)` | 是 |  | 分诊时间 |
| `display_order` | `int4` | 是 |  | 候诊显示顺序 |
| `slot_id` | `int8` | 是 |  | 号源标识（门诊预约） |
| `service_type_code` | `varchar(255)` | 是 |  | 服务类型编码 |
| `appointment_type_code` | `varchar(255)` | 是 |  | 预约类型编码 |
| `start_instant` | `timestamptz(6)` | 是 |  | 计划开始时间 |
| `end_instant` | `timestamptz(6)` | 是 |  | 计划结束时间 |
| `cancel_reason` | `varchar(255)` | 是 |  | 取消/终态原因（文本） |
| `cancellation_reason_code` | `varchar(255)` | 是 |  | 取消/终态原因编码 |
| `cancellation_at` | `timestamptz(6)` | 是 |  | 取消/过号时间 |
| `called_at` | `timestamptz(6)` | 是 |  | 最近叫号时间 |
| `last_practitioner_id` | `int8` | 是 |  | 最近叫号医师标识 |
| `origin_channel` | `varchar(255)` | 是 |  | 渠道编码（KIOSK/MINIAPP/COUNTER 等） |
| `origin_channel_session_id` | `varchar(255)` | 是 |  | 渠道会话标识 |
| `origin_source_device_id` | `int8` | 是 |  | 来源设备标识 |
| `origin_operator_id` | `int8` | 是 |  | 代操作操作者标识 |
| `origin_client_app_version` | `varchar(255)` | 是 |  | 客户端版本号 |
| `healthcare_service_id` | `int8` | 是 |  | 冗余：门诊防重（同 patient+service+booking_date） |
| `booking_date` | `date` | 是 |  | 冗余：预约自然日（Asia/Shanghai） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
