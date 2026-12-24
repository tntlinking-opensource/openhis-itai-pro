# peis_service_request_ext

| 项 | 说明 |
|----|------|
| 表名 | `peis_service_request_ext` |
| 域 | 体检（PEIS） |
| 说明 | 体检 ServiceRequest 执行/外发扩展（无 barcode，D6） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 18 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `service_request_id` | `int8` | 否 |  | 服务请求标识（主键） |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `org_id` | `int8` | 是 |  | 机构标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `exec_status_enum` | `varchar(64)` | 否 | 'pending' | 执行状态枚举 |
| `lis_dispatch_enum` | `varchar(64)` | 否 | 'notSent' | LIS 外发状态枚举 |
| `pacs_dispatch_enum` | `varchar(64)` | 否 | 'notSent' | PACS 外发状态枚举 |
| `lis_fail_count` | `int4` | 否 | 0 | LIS 外发失败次数（人工补传成功后清零） |
| `lis_last_error` | `varchar(512)` | 是 |  | LIS 最近一次外发失败原因摘要 |
| `pacs_fail_count` | `int4` | 否 | 0 | PACS 外发失败次数（人工补传成功后清零） |
| `pacs_last_error` | `varchar(512)` | 是 |  | PACS 最近一次外发失败原因摘要 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
