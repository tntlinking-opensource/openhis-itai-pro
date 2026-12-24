# mrms_homepage_diagnosis

| 项 | 说明 |
|----|------|
| 表名 | `mrms_homepage_diagnosis` |
| 域 | 病案（MRMS） |
| 说明 | mrms首页诊断 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 23 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `case_record_id` | `BIGINT` | 否 |  | 病案记录标识 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `diag_type_code` | `VARCHAR(32)` | 否 |  | diag类型编码 |
| `sort_no` | `INTEGER` | 否 | 0 | 排序号 |
| `diag_code` | `VARCHAR(32)` | 是 |  | diag编码 |
| `diag_name` | `VARCHAR(200)` | 是 |  | diag名称 |
| `adm_cond_code` | `VARCHAR(16)` | 是 |  | admcond编码 |
| `maindiag_flag` | `VARCHAR(3)` | 是 |  | maindiag标志位 |
| `vali_flag` | `VARCHAR(3)` | 否 | '1' | vali标志位 |
| `out_ill_status_code` | `VARCHAR(8)` | 是 |  | 诊断转归/病情（结算清单；1治愈2好转3未愈4死亡9其他） |
| `confirm_time` | `TIMESTAMP WITHOUT TIME ZONE` | 是 |  | 确诊时间（结算清单；手填） |
| `diag_remark` | `VARCHAR(200)` | 是 |  | 说明（结算清单；手填） |
| `confirm_dr_id` | `BIGINT` | 是 |  | 诊断医生 practitionerId（出院诊断下拉；对齐老 confirmDoctorId） |
| `confirm_dr_name` | `VARCHAR(64)` | 是 |  | 诊断医生姓名（选下拉时冗余；对齐老 confirmDoctor 展示） |
| `need_yb_up` | `VARCHAR(3)` | 是 |  | 是否上传医保（1是 0否；对齐老 needYbUp） |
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
