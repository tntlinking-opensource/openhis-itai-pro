# wkf_service_request_detail

| 项 | 说明 |
|----|------|
| 表名 | `wkf_service_request_detail` |
| 域 | 工作流与供应（WKF） |
| 说明 | 工作流 service request detail |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 14 |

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
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `service_req_id` | `int8` | 否 |  | 服务申请明细子实体 |
| `target_table` | `varchar(64)` | 是 |  | 明细目标表名（如 dia_body_structure、adm_specimen_definition） |
| `target_id` | `int8` | 是 |  | 明细目标表主键 |
| `remark` | `varchar(255)` | 是 |  | 明细备注 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
