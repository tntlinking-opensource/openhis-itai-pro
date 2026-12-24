# mrms_homepage_icu

| 项 | 说明 |
|----|------|
| 表名 | `mrms_homepage_icu` |
| 域 | 病案（MRMS） |
| 说明 | 病案首页重症监护行（4101A icuinfo / 4401 icuinfo） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 16 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  |  |
| `case_record_id` | `BIGINT` | 否 |  |  |
| `tenant_id` | `BIGINT` | 否 |  |  |
| `sort_no` | `INTEGER` | 否 | 0 |  |
| `scs_cutd_ward_type` | `VARCHAR(8)` | 是 |  | 重症监护病房类型（ICU_TYPE：1 CCU…7 ICU / 9 其他） |
| `scs_cutd_inpool_time` | `TIMESTAMP` | 是 |  | 进入重症监护时间 |
| `scs_cutd_exit_time` | `TIMESTAMP` | 是 |  | 退出重症监护时间 |
| `scs_cutd_sum_dura` | `VARCHAR(16)` | 是 |  | 合计时长 天/时/分（例 1/13/24） |
| `vali_flag` | `VARCHAR(3)` | 否 | '1' |  |
| `created_at` | `TIMESTAMP` | 否 |  |  |
| `updated_at` | `TIMESTAMP` | 是 |  |  |
| `created_by` | `BIGINT` | 是 |  |  |
| `updated_by` | `BIGINT` | 是 |  |  |
| `is_deleted` | `BOOLEAN` | 否 | FALSE |  |
| `deleted_at` | `TIMESTAMP` | 是 |  |  |
| `deleted_by` | `BIGINT` | 是 |  |  |

## 备注

数据库外键：

- `case_record_id` → `mrms_case_record.id`

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
