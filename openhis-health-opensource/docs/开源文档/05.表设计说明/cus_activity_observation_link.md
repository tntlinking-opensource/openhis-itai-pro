# cus_activity_observation_link

| 项 | 说明 |
|----|------|
| 表名 | `cus_activity_observation_link` |
| 域 | 自定义（CUS） |
| 说明 | 体检项目 AD ↔ 小项 OD 绑定 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `org_id` | `int8` | 是 |  | 机构标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `activity_definition_id` | `int8` | 否 |  | 活动定义标识 |
| `observation_definition_id` | `int8` | 否 |  | 观察项定义标识 |
| `sort_num` | `int4` | 否 | 0 | 排序号 |
| `required_flag` | `bool` | 否 | true | 是否必填 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
