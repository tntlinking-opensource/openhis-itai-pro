# yb_recon_detail

| 项 | 说明 |
|----|------|
| 表名 | `yb_recon_detail` |
| 域 | 医保（YB） |
| 说明 | 医保 recon detail |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `contract_bus_no` | `VARCHAR(64)` | 否 |  | 合同bus编号 |
| `setl_optins` | `VARCHAR(6)` | 是 |  | 结算optins |
| `clr_type` | `VARCHAR(6)` | 是 |  | clr类型 |
| `refd_setl_flag` | `VARCHAR(3)` | 是 |  | refd结算标志位 |
| `stmt_begndate` | `DATE` | 是 |  | stmt开始日期 |
| `stmt_enddate` | `DATE` | 是 |  | stmt结束日期 |
| `upload_file_qury_no` | `VARCHAR(64)` | 是 |  | 上传filequry编号 |
| `upload_filename` | `VARCHAR(200)` | 是 |  | 上传filename |
| `result_file_qury_no` | `VARCHAR(64)` | 是 |  | resultfilequry编号 |
| `result_filename` | `VARCHAR(200)` | 是 |  | 结果filename |
| `dld_endtime` | `VARCHAR(30)` | 是 |  | 下载结束时间 |
| `row_count` | `INTEGER` | 是 |  | 行数 |
| `mismatch_count` | `INTEGER` | 是 |  | 不一致笔数 |
| `result_json` | `TEXT` | 是 |  | 结果JSON |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
