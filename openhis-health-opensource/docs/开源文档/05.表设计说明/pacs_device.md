# pacs_device

| 项 | 说明 |
|----|------|
| 表名 | `pacs_device` |
| 域 | 影像（PACS） |
| 说明 | 检查设备台账 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 17 |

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
| `device_code` | `varchar(64)` | 否 |  | 业务编码；租户内未软删唯一（领域校验） |
| `name` | `varchar(128)` | 否 |  | 设备名称 |
| `modality_code` | `varchar(32)` | 否 |  | 模态码 |
| `ae_title` | `varchar(64)` | 是 |  | DICOM AE Title |
| `station_name` | `varchar(128)` | 是 |  | 机房/室名 |
| `enabled_flag` | `bool` | 否 | true | 是否启用 |
| `sort_order` | `int4` | 是 |  | 列表排序 |
| `remark` | `varchar(512)` | 是 |  | 备注 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
