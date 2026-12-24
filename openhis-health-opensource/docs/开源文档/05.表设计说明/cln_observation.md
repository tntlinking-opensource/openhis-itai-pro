# cln_observation

| 项 | 说明 |
|----|------|
| 表名 | `cln_observation` |
| 域 | 临床（CLN） |
| 说明 | 临床观察实例（体检小项/分科结论/LIS 投影） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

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
| `encounter_id` | `int8` | 否 |  | 就诊标识 |
| `service_request_id` | `int8` | 是 |  | 服务请求标识 |
| `definition_id` | `int8` | 否 |  | 观察项定义标识 |
| `code` | `varchar(255)` | 是 |  | 观察项编码 |
| `value_quantity` | `numeric(18, 6)` | 是 |  | 数值结果 |
| `value_string` | `text` | 是 |  | 文本结果 |
| `value_codeable_concept` | `varchar(512)` | 是 |  | 编码概念结果 |
| `interpretation_code` | `varchar(64)` | 是 |  | 解读编码 |
| `status_enum` | `varchar(64)` | 否 |  | 状态枚举 |
| `effective_time` | `timestamptz(6)` | 是 |  | 有效时间 |
| `source_observation_id` | `int8` | 是 |  | 来源观察实例标识（LIS 投影时指向 lis_observation.id） |
| `source_module_enum` | `varchar(32)` | 是 |  | 来源模块枚举 |
| `performer_id` | `int8` | 是 |  | 执行人标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
