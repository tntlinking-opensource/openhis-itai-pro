# yb_detail_audit_hit

| 项 | 说明 |
|----|------|
| 表名 | `yb_detail_audit_hit` |
| 域 | 医保（YB） |
| 说明 | 明细审核违规头（3101 result 行） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 26 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `jr_id` | `VARCHAR(64)` | 否 |  | 平台违规结果 ID |
| `task_id` | `VARCHAR(64)` | 是 |  |  |
| `trig_scen` | `VARCHAR(8)` | 是 |  |  |
| `contract_bus_no` | `VARCHAR(64)` | 是 |  |  |
| `mdtrt_id` | `VARCHAR(64)` | 是 |  |  |
| `patn_id` | `VARCHAR(64)` | 是 |  |  |
| `rule_id` | `VARCHAR(64)` | 是 |  |  |
| `rule_name` | `VARCHAR(256)` | 是 |  |  |
| `vola_cont` | `VARCHAR(2000)` | 是 |  |  |
| `vola_amt` | `NUMERIC(18, 4)` | 是 |  |  |
| `sev_deg` | `VARCHAR(8)` | 是 |  |  |
| `vola_bhvr_type` | `VARCHAR(8)` | 是 |  |  |
| `dr_codg` | `VARCHAR(64)` | 是 |  | 责任医师编码（统计页） |
| `dr_name` | `VARCHAR(128)` | 是 |  |  |
| `dept_codg` | `VARCHAR(64)` | 是 |  |  |
| `dept_name` | `VARCHAR(128)` | 是 |  |  |
| `operator_id` | `BIGINT` | 是 |  |  |
| `created_at` | `TIMESTAMP` | 否 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
