# peis_common_result

| 项 | 说明 |
|----|------|
| 表名 | `peis_common_result` |
| 域 | 体检（PEIS） |
| 说明 | 分科常见结果模板 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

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
| `observation_definition_id` | `int8` | 是 |  | 观察项定义标识 |
| `dept_org_id` | `int8` | 是 |  | 科室机构标识 |
| `display` | `varchar(512)` | 否 |  | 展示文本 |
| `value_string` | `text` | 是 |  | 结果文本 |
| `interpretation_code` | `varchar(64)` | 是 |  | 解读编码 |
| `sort_num` | `int4` | 否 | 0 | 排序号 |
| `status_enum` | `varchar(64)` | 否 | 'active' | 状态枚举 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
