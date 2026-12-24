# yb_catalog_download_cursor

| 项 | 说明 |
|----|------|
| 表名 | `yb_catalog_download_cursor` |
| 域 | 医保（YB） |
| 说明 | 医保目录下载游标历史（每次成功入库追加一行，取最新一条为下次 1301 起点） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 15 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `infno` | `VARCHAR(16)` | 否 |  | 接口编号 |
| `local_ver` | `VARCHAR(64)` | 否 | '0' | 医保目录下载游标（1301/1305 等文件型接口） |
| `last_file_qury_no` | `VARCHAR(40)` | 是 |  | lastfilequry编号 |
| `last_filename` | `VARCHAR(200)` | 是 |  | 最近文件名 |
| `last_success_at` | `TIMESTAMP` | 是 |  | last成功时间 |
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
