# yb_institution_catalog_match

| 项 | 说明 |
|----|------|
| 表名 | `yb_institution_catalog_match` |
| 域 | 医保（YB） |
| 说明 | 医保1317医药机构目录匹配本地镜像 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 30 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `contract_id` | `BIGINT` | 否 |  |  |
| `fixmedins_code` | `VARCHAR(30)` | 是 |  |  |
| `medins_list_codg` | `VARCHAR(30)` | 否 |  | 定点医药机构目录编号（院内编码） |
| `medins_list_name` | `VARCHAR(200)` | 是 |  |  |
| `insu_admdvs` | `VARCHAR(6)` | 是 |  |  |
| `list_type` | `VARCHAR(30)` | 否 |  | 目录类别 |
| `med_list_codg` | `VARCHAR(30)` | 否 |  | 医疗目录编码（国家医保码） |
| `begndate` | `DATE` | 是 |  |  |
| `enddate` | `DATE` | 是 |  |  |
| `aprvno` | `VARCHAR(30)` | 是 |  |  |
| `dosform` | `VARCHAR(200)` | 是 |  |  |
| `exct_cont` | `VARCHAR(2000)` | 是 |  |  |
| `item_cont` | `VARCHAR(2000)` | 是 |  |  |
| `prcunt` | `VARCHAR(100)` | 是 |  |  |
| `spec` | `VARCHAR(200)` | 是 |  |  |
| `pacspec` | `VARCHAR(100)` | 是 |  |  |
| `memo` | `VARCHAR(500)` | 是 |  |  |
| `vali_flag` | `VARCHAR(16)` | 是 |  | 有效标志 |
| `rid` | `VARCHAR(40)` | 是 |  |  |
| `updt_time` | `TIMESTAMP` | 是 |  |  |
| `poolarea_no` | `VARCHAR(6)` | 是 |  |  |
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
