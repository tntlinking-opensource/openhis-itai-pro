# bkg_group_checkup_batch

| 项 | 说明 |
|----|------|
| 表名 | `bkg_group_checkup_batch` |
| 域 | 预约（BKG） |
| 说明 | 团检批次：日期、容量、关联 Schedule |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 20 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `org_id` | `BIGINT` | 否 |  | 团检单位主键 |
| `batch_name` | `VARCHAR(128)` | 否 |  | 批次名称 |
| `package_id` | `BIGINT` | 是 |  | 默认套餐主键 |
| `schedule_id` | `BIGINT` | 是 |  | 关联号源日程 |
| `booking_date` | `DATE` | 否 |  | 体检日期 |
| `start_time` | `TIME` | 是 |  | 时段开始 |
| `end_time` | `TIME` | 是 |  | 时段结束 |
| `capacity_limit` | `INT` | 否 | 0 | 容量上限 |
| `booked_count` | `INT` | 否 | 0 | 已预约人数 |
| `status_code` | `VARCHAR(32)` | 否 | 'DRAFT' | 状态：DRAFT / OPEN / CLOSED 等 |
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
