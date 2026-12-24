# prt_print_event_log

| 项 | 说明 |
|----|------|
| 表名 | `prt_print_event_log` |
| 域 | 打印（PRT） |
| 说明 | 打印审计日志 PrintLog |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 否 |  | 租户标识 |
| `organization_id` | `int8` | 是 |  | 机构标识 |
| `trace_id` | `varchar(64)` | 否 |  | 追踪标识 |
| `bus_no` | `varchar(64)` | 否 |  | 业务编号 |
| `binding_code` | `varchar(64)` | 是 |  | 绑定编码 |
| `template_version` | `int4` | 是 |  | 模板version |
| `status` | `varchar(16)` | 否 |  | 状态 |
| `printer_name` | `varchar(128)` | 是 |  | 打印机名称 |
| `copies` | `int4` | 是 |  | 份数 |
| `content_hash` | `varchar(64)` | 是 |  | content哈希 |
| `error_code` | `varchar(64)` | 是 |  | 错误编码 |
| `error_message` | `varchar(512)` | 是 |  | 错误消息 |
| `biz_ref_json` | `jsonb` | 是 |  | 业务引用JSON |
| `client_type` | `varchar(32)` | 是 |  | 客户端类型 |
| `operator_id` | `int8` | 是 |  | 操作人标识 |
| `operator_name` | `varchar(128)` | 是 |  | 操作人名称 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
