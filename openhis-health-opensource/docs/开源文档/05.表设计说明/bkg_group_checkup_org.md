# bkg_group_checkup_org

| 项 | 说明 |
|----|------|
| 表名 | `bkg_group_checkup_org` |
| 域 | 预约（BKG） |
| 说明 | 团检签约单位 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `org_code` | `VARCHAR(64)` | 否 |  | 单位编码 |
| `org_name` | `VARCHAR(128)` | 否 |  | 单位名称 |
| `contact_name` | `VARCHAR(64)` | 是 |  | 联系人 |
| `contact_phone` | `VARCHAR(32)` | 是 |  | 联系电话 |
| `settlement_mode` | `VARCHAR(32)` | 是 |  | 结算方式 |
| `contract_year` | `VARCHAR(16)` | 是 |  | 合同年度 |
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
