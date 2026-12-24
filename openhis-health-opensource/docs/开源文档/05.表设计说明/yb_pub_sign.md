# yb_pub_sign

| 项 | 说明 |
|----|------|
| 表名 | `yb_pub_sign` |
| 域 | 医保（YB） |
| 说明 | 医保 pub sign |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 19 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_bus_no` | `VARCHAR(64)` | 否 |  | 合同bus编号 |
| `adm_vs` | `VARCHAR(16)` | 否 |  | 行政区划版本 |
| `fixmedins_code` | `VARCHAR(32)` | 否 |  | fixmedins编码 |
| `opter_no` | `VARCHAR(32)` | 否 |  | opter编号 |
| `sign_no` | `VARCHAR(64)` | 否 |  | 体征编号 |
| `sign_time` | `TIMESTAMP` | 否 |  | 体征时间 |
| `sign_date` | `DATE` | 否 |  | 体征日期 |
| `yb_username` | `VARCHAR(64)` | 是 |  | 医保username |
| `status` | `VARCHAR(8)` | 否 | '1' | 医保 9001 签到流水（对齐 yb_pub_sign） |
| `sign_out_time` | `TIMESTAMP` | 是 |  | 体征out时间 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `tenant_id` | `BIGINT` | 否 | 0 | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
