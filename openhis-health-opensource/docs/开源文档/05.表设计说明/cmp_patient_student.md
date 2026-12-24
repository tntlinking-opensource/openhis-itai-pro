# cmp_patient_student

| 项 | 说明 |
|----|------|
| 表名 | `cmp_patient_student` |
| 域 | 校务（Campus） |
| 说明 | 学生学籍档案（Campus 真源；非 adm_patient_student） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 42 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 否 |  |  |
| `org_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `patient_id` | `int8` | 是 |  |  |
| `name` | `varchar(128)` | 否 |  |  |
| `py_str` | `varchar(64)` | 是 |  |  |
| `wb_str` | `varchar(64)` | 是 |  |  |
| `gender_enum` | `varchar(32)` | 是 |  |  |
| `age` | `int4` | 是 |  |  |
| `birthday` | `date` | 是 |  |  |
| `student_no` | `varchar(64)` | 否 |  | 学号（← peis student_id） |
| `id_card` | `varchar(32)` | 是 |  |  |
| `phone` | `varchar(32)` | 是 |  |  |
| `college_id` | `int8` | 否 |  | 所属学院 → cmp_campus_college.id |
| `college_name` | `varchar(128)` | 是 |  |  |
| `campus_code` | `varchar(64)` | 否 |  | 所属校区编码 |
| `major` | `varchar(128)` | 是 |  |  |
| `major_code` | `varchar(64)` | 是 |  |  |
| `edu_level_enum` | `varchar(32)` | 是 |  |  |
| `enroll_time` | `timestamptz(6)` | 是 |  |  |
| `leave_time` | `timestamptz(6)` | 是 |  |  |
| `grade` | `varchar(32)` | 是 |  |  |
| `school_year` | `int4` | 是 |  |  |
| `class_name` | `varchar(128)` | 是 |  | 班级名 |
| `study_years` | `int4` | 是 |  | 学制（年），如本科 4 |
| `study_type_enum` | `varchar(32)` | 是 |  |  |
| `school_status_enum` | `varchar(32)` | 否 | 'IN_SCHOOL' |  |
| `physical_exam_result_enum` | `varchar(32)` | 是 |  |  |
| `native_place` | `varchar(128)` | 是 |  |  |
| `counselor_name` | `varchar(128)` | 是 |  |  |
| `counselor_phone` | `varchar(32)` | 是 |  |  |
| `address` | `varchar(512)` | 是 |  |  |
| `doorplate` | `varchar(64)` | 是 |  |  |
| `active_flag` | `bool` | 否 | true |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
