# adm_device

| 项 | 说明 |
|----|------|
| 表名 | `adm_device` |
| 域 | 行政管理（ADM） |
| 说明 | 管理域检验/科室设备台账（合管设备） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 24 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `int8` | 否 |  |  |
| `tenant_id` | `int8` | 是 |  |  |
| `created_at` | `timestamptz(6)` | 否 |  |  |
| `updated_at` | `timestamptz(6)` | 是 |  |  |
| `created_by` | `int8` | 是 |  |  |
| `updated_by` | `int8` | 是 |  |  |
| `is_deleted` | `bool` | 否 | false |  |
| `deleted_at` | `timestamptz(6)` | 是 |  |  |
| `deleted_by` | `int8` | 是 |  |  |
| `version` | `int4` | 否 | 0 |  |
| `bus_no` | `varchar(255)` | 否 |  | 设备业务编码（BusinessSequence 生成） |
| `name` | `varchar(255)` | 否 |  |  |
| `py_str` | `varchar(255)` | 是 |  |  |
| `wb_str` | `varchar(255)` | 是 |  |  |
| `org_id` | `int8` | 是 |  | 归属科室（adm_organization.id，可空） |
| `location_id` | `int8` | 是 |  |  |
| `status_enum` | `varchar(255)` | 否 | 'ACTIVE' | PublicationStatus.code |
| `category_code` | `varchar(255)` | 是 |  | 设备分类（术语 adm_device_category_code） |
| `model_number` | `varchar(255)` | 是 |  |  |
| `serial_number` | `varchar(255)` | 是 |  |  |
| `manufacturer_id` | `int8` | 是 |  | 生产厂家（cus_supplier.id） |
| `manufacture_date` | `date` | 是 |  |  |
| `expiration_date` | `date` | 是 |  |  |
| `description` | `varchar(500)` | 是 |  |  |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
