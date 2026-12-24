# zxplat_menus

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_menus` |
| 域 | 平台 |
| 说明 | 菜单 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 25 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `code` | `VARCHAR(128)` | 否 |  | 菜单编码 |
| `name` | `VARCHAR(256)` | 否 |  | 菜单名称 |
| `display_name` | `VARCHAR(256)` | 是 |  | 显示名称 |
| `icon` | `VARCHAR(128)` | 是 |  | 图标 |
| `path` | `VARCHAR(512)` | 是 |  | 路由路径 |
| `component` | `VARCHAR(512)` | 是 |  | 前端组件路径 |
| `permission_name` | `VARCHAR(256)` | 是 |  | 关联权限名称 |
| `parent_id` | `BIGINT` | 是 |  | 父菜单 ID |
| `sort_order` | `INTEGER` | 是 | 0 | 排序号 |
| `is_enabled` | `BOOLEAN` | 否 | true | 是否启用 |
| `is_hidden` | `BOOLEAN` | 否 | false | 是否隐藏 |
| `is_external` | `BOOLEAN` | 否 | false | 是否外链 |
| `external_url` | `VARCHAR(512)` | 是 |  | 外链 URL |
| `menu_type` | `VARCHAR(32)` | 否 | 'menu' | 菜单类型（menu/directory） |
| `remark` | `VARCHAR(512)` | 是 |  | 备注 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | false | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `keep_alive` | `BOOLEAN` | 是 |  | 是否缓存页面 |

## 备注

数据库外键：

- `parent_id` → `zxplat_menus.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
