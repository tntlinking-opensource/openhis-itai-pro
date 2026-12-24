# bkg_queue_display_config

| 项 | 说明 |
|----|------|
| 表名 | `bkg_queue_display_config` |
| 域 | 预约（BKG） |
| 说明 | 候诊叫号大屏：刷新间隔、语音播报 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `organization_id` | `BIGINT` | 否 |  | 机构标识 |
| `location_id` | `BIGINT` | 是 |  | 候诊区 Location 主键 |
| `display_title` | `VARCHAR(128)` | 是 |  | 大屏标题 |
| `refresh_seconds` | `INT` | 否 | 5 | 数据刷新间隔（秒） |
| `voice_enabled_flag` | `BOOLEAN` | 否 | FALSE | 是否启用语音叫号 |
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
