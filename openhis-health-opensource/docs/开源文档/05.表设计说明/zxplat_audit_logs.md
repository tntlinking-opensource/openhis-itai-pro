# zxplat_audit_logs

| 项 | 说明 |
|----|------|
| 表名 | `zxplat_audit_logs` |
| 域 | 平台 |
| 说明 | 实体变更审计日志（仅追加；与业务主表解耦） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 10 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `entity_type` | `VARCHAR(256)` | 否 |  | 实体简单类名 |
| `entity_id` | `BIGINT` | 否 |  | 实体 ID |
| `operation_type` | `VARCHAR(32)` | 否 |  | 操作类型（CREATE/UPDATE/DELETE 等 code） |
| `user_id` | `BIGINT` | 是 |  | 操作人 |
| `tenant_id` | `BIGINT` | 是 |  | 租户标识 |
| `ip_address` | `VARCHAR(64)` | 是 |  | IP 地址 |
| `user_agent` | `VARCHAR(512)` | 是 |  | 用户 agent |
| `changes` | `TEXT` | 是 |  | 变更内容（old/new JSON；完整序列化可能较大） |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |

## 写入路径与产品容量约束

| 项 | 说明 |
|----|------|
| 触发 | `AuditingEntityListener` 在实体 PostPersist / PostUpdate / PostRemove 采集快照 |
| 落库 | `AuditLogService`（`IAuditingStore`）→ 本表 |
| 异步 | 绑定有界线程池 Bean `frameworkAuditExecutor`（core=2 / max=4 / queue=2000）；队列满时丢弃最旧任务，**禁止**裸 `@Async` 无界开线程抢 Hikari |
| 排除 | 实现 `IExcludeFromAudit` 的实体不写本表（专用流水表，或高频明细以业务表为真源） |
| 排除示例 | `ChargeItem`、`Procedure`、`ProcedurePerformer`、`MedicationDispense`、`DeviceDispense`、`PrtPrintEventLog`、`VitalSignDetail`、`DocInventoryItemSnapshotEntity`、`YbInpatientFeeUpload`、`YbClinicFeeUpload`；以及安全日志、医保目录类实体等 |
| 保留 | **无自动清理 Job**。运维建议保留近 **7～14 天**，超期归档或删除 |
| 连接池 | 产品默认 Hikari `maximum-pool-size ≥ 50`（与审计有界写库一并部署），避免高峰整站（含登录）超时 |

框架说明真源：`docs/框架/包/审计.md`。

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- HTTP 访问摘要（`zxplat.access`）只打应用日志文件，**不写本表**。
- 本页只链到本开源文档目录。
