# bkg_hc_slot_template

| 项 | 说明 |
|----|------|
| 表名 | `bkg_hc_slot_template` |
| 域 | 预约（BKG） |
| 说明 | 体检号源时段模板（按机构记住上次配置） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 是 |  |  |
| `organization_id` | `BIGINT` | 否 |  |  |
| `slot_minutes` | `INT` | 是 |  |  |
| `am_start` | `TIME` | 是 |  |  |
| `am_end` | `TIME` | 是 |  |  |
| `pm_start` | `TIME` | 是 |  |  |
| `pm_end` | `TIME` | 是 |  |  |
| `capacity_json` | `TEXT` | 是 |  | 各合同类型默认容量 JSON，如 {"STUDENT":0,"STAFF":0}；默认全 0 |
| `rest_weekdays` | `VARCHAR(32)` | 是 |  | 模板休息日 ISO 1-7 逗号分隔 |
| `campus_codes_json` | `TEXT` | 是 |  | 生成时展开的校区编码列表 JSON；无校区模块可空 |
| `created_at` | `TIMESTAMPTZ` | 否 |  |  |
| `updated_at` | `TIMESTAMPTZ` | 是 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |
| `version` | `INT` | 否 | 0 |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
