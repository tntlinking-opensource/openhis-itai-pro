# adm_patient

| 项 | 说明 |
|----|------|
| 表名 | `adm_patient` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域 patient |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 46 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  | 主键 |
| `tenant_id` | `int8` | 是 |  | 租户标识 |
| `created_at` | `timestamptz(6)` | 否 |  | 创建时间 |
| `updated_at` | `timestamptz(6)` | 是 |  | 最后更新时间 |
| `created_by` | `int8` | 是 |  | 创建人 |
| `updated_by` | `int8` | 是 |  | 最后更新人 |
| `is_deleted` | `bool` | 否 | false | 软删标记 |
| `deleted_at` | `timestamptz(6)` | 是 |  | 删除时间 |
| `deleted_by` | `int8` | 是 |  | 删除人 |
| `version` | `int4` | 否 | 0 | 乐观锁版本号 |
| `bus_no` | `varchar(255)` | 否 |  | 患者聚合根实体 |
| `name` | `varchar(255)` | 否 |  | 患者姓名 |
| `name_json` | `varchar(255)` | 是 |  | 姓名扩展 JSON |
| `gender_enum` | `varchar(255)` | 否 |  | 性别编码 |
| `birth_date` | `date` | 是 |  | 出生日期 |
| `status_enum` | `varchar(255)` | 否 |  | 患者状态编码 |
| `active_flag` | `bool` | 否 |  | 启用标记 |
| `temp_flag` | `bool` | 否 |  | 临时建档标记 |
| `id_card` | `varchar(255)` | 是 |  | 身份证号 |
| `marital_status_enum` | `varchar(255)` | 是 |  | 婚姻状态编码 |
| `prfs_enum` | `varchar(255)` | 是 |  | 职业编码 |
| `phone` | `varchar(255)` | 是 |  | 联系电话 |
| `address` | `varchar(255)` | 是 |  | 地址 |
| `address_province` | `varchar(255)` | 是 |  | 地址province |
| `address_city` | `varchar(255)` | 是 |  | 地址city |
| `address_district` | `varchar(255)` | 是 |  | 地址district |
| `address_street` | `varchar(255)` | 是 |  | 地址street |
| `address_extend_json` | `varchar(255)` | 是 |  | 主要地址 |
| `nationality_code` | `varchar(255)` | 是 |  | 民族编码 |
| `py_str` | `varchar(255)` | 是 |  | 拼音码 |
| `wb_str` | `varchar(255)` | 是 |  | 五笔码 |
| `blood_type_abo` | `int4` | 是 |  | blood类型abo |
| `blood_type_rh` | `int4` | 是 |  | blood类型rh |
| `work_company` | `varchar(255)` | 是 |  | 血型 |
| `native_place` | `varchar(255)` | 是 |  | 籍贯 |
| `country_code` | `varchar(255)` | 是 |  | 国家地区编码 |
| `link_name` | `varchar(255)` | 是 |  | link名称 |
| `link_relation_code` | `int4` | 是 |  | linkrelation编码 |
| `link_telcom` | `varchar(255)` | 是 |  | 联系电话 |
| `link_jsons` | `varchar(255)` | 是 |  | 主要联系人 |
| `deceased_date` | `timestamptz(6)` | 是 |  | 死亡时间 |
| `deceased_reason` | `varchar(255)` | 是 |  | 死亡原因 |
| `organization_id` | `int8` | 否 |  | 建档机构标识 |
| `merged_target_patient_id` | `int8` | 是 |  | 合并目标患者标识 |
| `merged_at` | `timestamptz(6)` | 是 |  | 合并时间 |
| `education_level_code` | `varchar(32)` | 是 |  | 学历层次字典编码（EducationLevel，如 PREPARATORY/UNDERGRADUATE/POSTGRADUATE/DOCTORAL） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
