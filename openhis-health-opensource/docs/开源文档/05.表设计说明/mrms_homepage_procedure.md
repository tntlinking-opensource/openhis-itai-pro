# mrms_homepage_procedure

| 项 | 说明 |
|----|------|
| 表名 | `mrms_homepage_procedure` |
| 域 | 病案（MRMS） |
| 说明 | mrms首页处置 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 33 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `case_record_id` | `BIGINT` | 否 |  | 病案记录标识 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `sort_no` | `INTEGER` | 否 | 0 | 排序号 |
| `oprn_oprt_code` | `VARCHAR(32)` | 是 |  | 手术操作编码 |
| `oprn_oprt_name` | `VARCHAR(200)` | 是 |  | 手术操作名称 |
| `oprn_date` | `DATE` | 是 |  | 手术日期 |
| `main_oprn_flag` | `VARCHAR(3)` | 是 |  | 是否主手术 |
| `oprn_level_code` | `VARCHAR(16)` | 是 |  | 手术级别字典码（4401 oprn_level） |
| `oprn_incision_code` | `VARCHAR(16)` | 是 |  | 切口愈合类别/切口字典码（4401 oprn_incision） |
| `heal_grade_code` | `VARCHAR(16)` | 是 |  | 愈合等级字典码（4401 heal_grade） |
| `anst_way_code` | `VARCHAR(16)` | 是 |  | 麻醉方式字典码（4401 anst_way） |
| `oper_dr_name` | `VARCHAR(50)` | 是 |  | 术者姓名（4401 oper_dr_name） |
| `anst_dr_name` | `VARCHAR(50)` | 是 |  | 麻醉医师姓名（4401 anst_dr_name） |
| `oper_dr_code` | `VARCHAR(32)` | 是 |  | 术者医保医师代码（4101A oper_dr_code） |
| `anst_dr_code` | `VARCHAR(32)` | 是 |  | 麻醉医师医保医师代码（4101A anst_dr_code） |
| `vali_flag` | `VARCHAR(3)` | 否 | '1' | 有效标志 |
| `asit_1_name` | `VARCHAR(50)` | 是 |  | 一助姓名（终改；4401 asit_1_name） |
| `asit_2_name` | `VARCHAR(50)` | 是 |  | 二助姓名（终改；4401 asit_name2） |
| `nurse_name` | `VARCHAR(50)` | 是 |  | 配合护士姓名（终改） |
| `oprn_time` | `timestamptz(6)` | 是 |  | 手术时间（业务终改；非计费 occurrence_time；可推导 oprn_date） |
| `anst_start_time` | `timestamptz(6)` | 是 |  | 麻醉开始时间（回显/终改） |
| `anst_end_time` | `timestamptz(6)` | 是 |  | 麻醉结束时间（回显/终改） |
| `specimen` | `VARCHAR(500)` | 是 |  | 样本（回显执行；可终改；与备注分列） |
| `note` | `VARCHAR(500)` | 是 |  | 备注（回显执行；可终改；与样本分列） |
| `send_lab_flag` | `bool` | 是 |  | 是否送检（回显/终改） |
| `created_at` | `TIMESTAMP` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMP` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMP` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |

## 备注

数据库外键：

- `case_record_id` → `mrms_case_record.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
