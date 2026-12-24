# dia_vital_sign_detail

| 项 | 说明 |
|----|------|
| 表名 | `dia_vital_sign_detail` |
| 域 | 诊断与体征 |
| 说明 | 生命体征/护理测量明细（通用字典项行） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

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
| `vital_sign_id` | `int8` | 否 |  | 生命体征体征标识 |
| `term_code` | `varchar(100)` | 否 |  | 术语体系 code（如 vital_signs_code） |
| `item_code` | `varchar(100)` | 否 |  | 字典项 code |
| `item_value` | `varchar(500)` | 否 |  | 字典项值 |
| `units` | `varchar(100)` | 是 |  | 单位 |
| `remark` | `varchar(500)` | 是 |  | 明细备注 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
