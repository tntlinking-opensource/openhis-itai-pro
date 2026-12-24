# yb_national_catalog_item

| 项 | 说明 |
|----|------|
| 表名 | `yb_national_catalog_item` |
| 域 | 医保（YB） |
| 说明 | 医保 national catalog item |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 32 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `contract_id` | `BIGINT` | 否 |  | 合同标识 |
| `list_type` | `VARCHAR(30)` | 否 |  | list类型 |
| `hilist_code` | `VARCHAR(30)` | 否 |  | hilist编码 |
| `hilist_name` | `VARCHAR(200)` | 是 |  | hilist名称 |
| `chrgitm_lv` | `VARCHAR(16)` | 是 |  | 国家医保目录镜像行（1312 查询 / 1301 解析入库） |
| `lmt_used_flag` | `VARCHAR(16)` | 是 |  | lmtused标志位 |
| `begndate` | `DATE` | 是 |  | 开始日期 |
| `enddate` | `DATE` | 是 |  | 结束日期 |
| `vali_flag` | `VARCHAR(16)` | 是 |  | vali标志位 |
| `spec` | `VARCHAR(200)` | 是 |  | 规格 |
| `dosform` | `VARCHAR(200)` | 是 |  | 剂型 |
| `aprvno` | `VARCHAR(100)` | 是 |  | 批准文号 |
| `pinyin` | `VARCHAR(100)` | 是 |  | 拼音 |
| `raw_json` | `TEXT` | 是 |  | 原始JSON |
| `source_infno` | `VARCHAR(16)` | 是 |  | 来源infno |
| `source_file_qury_no` | `VARCHAR(40)` | 是 |  | 1301 来源文件查询号（9102/1301） |
| `source_line_no` | `INTEGER` | 是 |  | 1301 TXT 行号（从 1 起）；NULL 表示 1312 等非文件行 |
| `prodentp_name` | `VARCHAR(200)` | 是 |  | 1301 生产企业名称（TXT 第 54 列） |
| `updt_time` | `TIMESTAMP` | 是 |  | updt时间 |
| `min_pac_cnt` | `VARCHAR(20)` | 是 |  | 1301 最小包装数量（规范第42列 / raw_json 下标41） |
| `min_pacunt` | `VARCHAR(30)` | 是 |  | 1301 最小包装单位（规范第43列 / raw_json 下标42） |
| `min_prepunt` | `VARCHAR(30)` | 是 |  | 1301 最小制剂单位（规范第44列 / raw_json 下标43） |
| `min_prcunt` | `VARCHAR(50)` | 是 |  | 1301 最小计价单位（规范第49列 / raw_json 下标48） |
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
