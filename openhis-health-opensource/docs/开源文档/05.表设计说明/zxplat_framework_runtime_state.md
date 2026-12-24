# zxplat_framework_runtime_state

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_framework_runtime_state` |
| 域 | 平台 |
| 说明 | 框架运行时状态 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 14 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `insight_code` | `VARCHAR(128)` | 否 |  | 洞察编码 |
| `category` | `VARCHAR(64)` | 是 |  | 分类 |
| `runtime_version` | `VARCHAR(64)` | 是 |  | 运行时版本 |
| `operator_user_id` | `BIGINT` | 是 |  | 操作人用户标识 |
| `session_started_at` | `TIMESTAMP` | 是 |  | 会话开始时间 |
| `org_category` | `VARCHAR(128)` | 是 |  | 机构类别 |
| `org_name` | `VARCHAR(256)` | 是 |  | 机构名称 |
| `deployment_fingerprint` | `VARCHAR(128)` | 是 |  | 部署指纹 |
| `license_customer` | `VARCHAR(256)` | 是 |  | 许可证客户 |
| `license_not_after` | `TIMESTAMP` | 是 |  | 许可证失效时间 |
| `payload_json` | `TEXT` | 是 |  | 载荷 JSON |
| `observed_at` | `TIMESTAMP` | 是 |  | 观测时间 |
| `received_at` | `TIMESTAMP` | 否 |  | 接收时间 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
