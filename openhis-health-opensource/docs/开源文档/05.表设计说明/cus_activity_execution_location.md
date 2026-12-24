# cus_activity_execution_location

| 项 | 说明 |
|----|------|
| 表名 | `cus_activity_execution_location` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 activity execution location（开立科室→执行科室规则） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 21 |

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
| `organization_id` | `int8` | 否 |  | 开立科室标识（与取药科室 organization_id 同口径） |
| `activity_definition_id` | `int8` | 是 |  | 诊疗定义标识；空表示该开立科室下该诊疗大类默认规则 |
| `activity_category_code` | `varchar(255)` | 否 |  | 活动类别编码 |
| `activity_type_code` | `varchar(64)` | 是 |  | 业务类型码（术语 activity_type_code / AD.type_enum）；可空。与 activity_definition_id 均为空时表示大类默认；本列有值且未绑单品时表示业务类型层（如检查下 DR→影像科） |
| `execution_org_id` | `int8` | 否 |  | 执行科室标识 |
| `execution_location_id` | `int8` | 是 |  | 执行位置标识 |
| `start_time` | `time(6)` | 是 |  | 生效开始时间 |
| `end_time` | `time(6)` | 是 |  | 生效结束时间 |
| `priority` | `int4` | 否 |  | 优先级（数值越小越优先，1 最优先；与取药科室一致） |
| `display_order` | `int4` | 是 |  | 展示顺序 |
| `remark` | `varchar(255)` | 是 |  | 备注 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
