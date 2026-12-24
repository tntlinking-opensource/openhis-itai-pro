# mrms_borrow_request

| 项 | 说明 |
|----|------|
| 表名 | `mrms_borrow_request` |
| 域 | 病案（MRMS） |
| 说明 | 病案借阅复印申请 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 25 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `case_record_id` | `BIGINT` | 否 |  | 病案记录标识 |
| `request_type_code` | `VARCHAR(16)` | 否 | 'borrow' | 申请类型编码 |
| `applicant_practitioner_id` | `BIGINT` | 是 |  | 申请人医护人员标识 |
| `applicant_name` | `VARCHAR(50)` | 是 |  | 申请人姓名 |
| `applicant_dept_name` | `VARCHAR(100)` | 是 |  | 申请人科室名称 |
| `purpose` | `VARCHAR(500)` | 是 |  | 借阅/复印目的 |
| `scope_desc` | `VARCHAR(500)` | 是 |  | 范围说明 |
| `copy_count` | `INTEGER` | 是 |  | 复印份数 |
| `patient_authorization_info` | `VARCHAR(500)` | 是 |  | 患者授权信息 |
| `status_code` | `VARCHAR(32)` | 否 |  | 申请状态编码 |
| `approve_comment` | `VARCHAR(500)` | 是 |  | 审批意见 |
| `approved_by` | `BIGINT` | 是 |  | 审批人标识 |
| `approved_at` | `TIMESTAMP` | 是 |  | 审批时间 |
| `borrowed_at` | `TIMESTAMP` | 是 |  | 借出时间 |
| `due_return_at` | `TIMESTAMP` | 是 |  | 应归还时间 |
| `returned_at` | `TIMESTAMP` | 是 |  | 归还时间 |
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
