# bkg_week_schedule_template_item

| 项 | 说明 |
|----|------|
| 表名 | `bkg_week_schedule_template_item` |
| 域 | 预约（BKG） |
| 说明 | TW 明细：weekday → T2 日模板 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `week_schedule_template_id` | `BIGINT` | 否 |  | 所属 TW 主键 |
| `weekday` | `INTEGER` | 否 |  | 星期：1=周一 … 7=周日（ISO） |
| `day_schedule_template_id` | `BIGINT` | 否 |  | 关联 bkg_schedule_template（T2） |
| `sort_no` | `INT` | 否 | 0 | 同 weekday 多行时的排序 |
| `enabled` | `BOOLEAN` | 否 | TRUE | 是否启用 |
| `created_at` | `TIMESTAMPTZ` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMPTZ` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `version` | `INT` | 否 | 0 | 乐观锁版本号 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
