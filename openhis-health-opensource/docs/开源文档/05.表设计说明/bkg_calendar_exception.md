# bkg_calendar_exception

| 项 | 说明 |
|----|------|
| 表名 | `bkg_calendar_exception` |
| 域 | 预约（BKG） |
| 说明 | T3 日历例外（07 §5.4） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `organization_id` | `BIGINT` | 是 |  | 机构/科室；空=全院 |
| `exception_date` | `DATE` | 否 |  | 例外日期或区间起点 |
| `range_end` | `DATE` | 是 |  | 区间终点；空=单日 |
| `exception_type` | `VARCHAR(16)` | 否 |  | 类型：CLOSED / REDUCED / OVERRIDE / EXTRA |
| `override_schedule_template_id` | `BIGINT` | 是 |  | REDUCED/OVERRIDE/EXTRA 时关联 T2 |
| `reason` | `VARCHAR(255)` | 是 |  | 原因说明 |
| `auto_apply_on_generate` | `BOOLEAN` | 否 | TRUE | 从模板生成 Schedule 时是否自动应用 |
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
