# einv_boss_line

| 项 | 说明 |
|----|------|
| 表名 | `einv_boss_line` |
| 域 | 电子票据 |
| 说明 | einvBoss行 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 25 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `document_id` | `BIGINT` | 否 |  | 文档标识 |
| `line_type` | `VARCHAR(10)` | 否 |  | line类型 |
| `line_no` | `INT` | 否 |  | line编号 |
| `charge_code` | `VARCHAR(50)` | 否 |  | 收费编码 |
| `charge_name` | `VARCHAR(200)` | 否 |  | 收费名称 |
| `std_amount` | `DECIMAL(14,2)` | 否 |  | std金额 |
| `amount` | `DECIMAL(14,2)` | 否 |  | 金额 |
| `quantity` | `DECIMAL(14,4)` | 是 |  | 数量 |
| `unit` | `VARCHAR(20)` | 是 |  | 单元 |
| `source_charge_item_id` | `BIGINT` | 是 |  | 来源收费项标识 |
| `adjusted` | `BOOLEAN` | 否 | FALSE | 是否已调整 |
| `adjust_reason` | `VARCHAR(500)` | 是 |  | adjust原因 |
| `item_name` | `VARCHAR(200)` | 是 |  | 清单具体项目名称（listDetail.name；可空时出站回落 charge_name） |
| `item_code` | `VARCHAR(50)` | 是 |  | 清单药品/项目编码（listDetail.code；医保 ybNo 优先） |
| `list_medical_care_type` | `VARCHAR(1)` | 是 |  | 清单医保药品分类（1甲/2乙/3丙） |
| `list_remark` | `VARCHAR(200)` | 是 |  | 清单备注（甲类/乙类/丙类/自费） |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `updated_by` | `BIGINT` | 是 |  |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |

## 备注

数据库外键：

- `document_id` → `einv_boss_document.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
