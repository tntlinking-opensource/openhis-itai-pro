# adm_healthcare_service

| 项 | 说明 |
|----|------|
| 表名 | `adm_healthcare_service` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 healthcare service |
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
| `name` | `varchar(255)` | 否 |  | 医疗服务聚合根，对应表 { adm_healthcare_service} |
| `type_code` | `varchar(255)` | 否 |  | 服务类型编码（type_code），区分普通门诊、专家门诊等服务类型 |
| `category_code` | `varchar(255)` | 是 |  | 服务类别编码（category_code），区分门诊、住院等服务大类 |
| `offered_org_id` | `int8` | 是 |  | 提供该服务的机构主键（offered_org_id），关联 { adm_organization} |
| `specialty_code` | `varchar(255)` | 是 |  | 专科码（specialty_code），如"CARDIOLOGY""SURGERY"，可为空 |
| `location_id` | `int8` | 是 |  | 服务所在地点主键，关联 { adm_location}，可为空 |
| `status_enum` | `varchar(255)` | 否 |  | 服务状态码（status_enum，String code） |
| `active_flag` | `bool` | 否 |  | 服务是否处于激活可用状态，与 statusEnum=ACTIVE 联动维护 |
| `appointment_required_flag` | `bool` | 是 |  | 预约是否必填标志，true 表示患者必须预约后才可就诊 |
| `yb_no` | `varchar(255)` | 是 |  | 医保编号（yb_no）已废弃业务读写；存量列可空，新业务取绑定诊查费 AD |
| `bus_no` | `varchar(255)` | 是 |  | 业务编号（bus_no），系统内唯一标识医疗服务的人读编码，可为空 |
| `comment` | `varchar(255)` | 是 |  | 备注说明，对外展示的补充描述，可为空 |
| `extra_details` | `varchar(255)` | 是 |  | 扩展详情（JSON 字符串），存储结构化附加信息，可为空 |
| `contact` | `varchar(255)` | 是 |  | 联系方式（JSON 字符串），医疗服务对外联系信息，可为空 |
| `activity_ids` | `varchar(512)` | 是 |  | 诊查费 ActivityDefinition 主键 CSV（逗号分隔）；零元号可空；见 DM-ADM-007 BR-HCS-010～012 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
