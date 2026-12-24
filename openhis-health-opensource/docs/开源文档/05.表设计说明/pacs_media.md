# pacs_media

| 项 | 说明 |
|----|------|
| 表名 | `pacs_media` |
| 域 | 影像（PACS） |
| 说明 | 关键图/截图对象键索引 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 13 |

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
| `work_item_id` | `int8` | 否 |  | 所属检查工单 |
| `object_key` | `varchar(512)` | 否 |  | 对象存储键；租户内唯一 |
| `content_type` | `varchar(64)` | 否 |  | 内容类型，仅 image/jpeg 或 image/png |
| `source_enum` | `varchar(32)` | 否 |  | 来源枚举 code：KEY_IMAGE / SCREENSHOT |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
