# adm_pr_assign

| 项 | 说明 |
|----|------|
| 表名 | `adm_pr_assign` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 pr assign |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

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
| `name` | `varchar(255)` | 是 |  | 名称 |
| `active_flag` | `bool` | 否 | true | 是否启用 |
| `practitioner_id` | `int8` | 否 |  | 医护人员标识 |
| `org_id` | `int8` | 是 |  | 机构/科室标识；可空（仅挂角色未配管辖科室时） |
| `location_id` | `int8` | 是 |  | 位置标识；可空（仅挂角色未配库房/药房/病区时） |
| `specialty_code` | `varchar(64)` | 是 |  | specialty编码 |
| `type_code` | `int4` | 是 |  | 类型编码 |
| `role_id` | `int8` | 否 |  | 岗位分配聚合根（{ adm_pr_assign}） |

## 备注

数据库外键：

- `role_id` → `zxplat_roles.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
