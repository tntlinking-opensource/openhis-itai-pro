# bkg_diagnostic_resource_map

| 项 | 说明 |
|----|------|
| 表名 | `bkg_diagnostic_resource_map` |
| 域 | 预约（BKG） |
| 说明 | 医技预约：检查项目与 Schedule/设备/诊室映射 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `organization_id` | `BIGINT` | 否 |  | 机构标识 |
| `activity_definition_id` | `BIGINT` | 是 |  | 检查项目（ActivityDefinition）主键 |
| `service_category_code` | `VARCHAR(64)` | 是 |  | 服务类别编码 |
| `schedule_id` | `BIGINT` | 是 |  | 关联号源日程主键 |
| `location_id` | `BIGINT` | 是 |  | 执行地点主键 |
| `device_id` | `BIGINT` | 是 |  | 设备主键 |
| `resource_name` | `VARCHAR(128)` | 是 |  | 展示名称 |
| `active_flag` | `BOOLEAN` | 否 | TRUE | 是否启用 |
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
