# adm_practitioner

| 项 | 说明 |
|----|------|
| 表名 | `adm_practitioner` |
| 域 | 行政管理（ADM） |
| 说明 | 医务人员主数据 |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 35 |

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
| `version` | `int8` | 否 | 0 | 乐观锁版本号 |
| `name` | `varchar(255)` | 否 |  | 人员姓名 |
| `name_json` | `varchar(2000)` | 是 |  | 其他名称 JSON（曾用名、英文名等） |
| `py_str` | `varchar(255)` | 是 |  | 姓名拼音检索码 |
| `wb_str` | `varchar(255)` | 是 |  | 姓名五笔检索码 |
| `gender_enum` | `varchar(255)` | 否 |  | 行政性别编码 |
| `birth_date` | `date` | 是 |  | 出生日期 |
| `deceased_date` | `timestamptz(6)` | 是 |  | 死亡时间 |
| `phone` | `varchar(50)` | 是 |  | 联系电话 |
| `address_province` | `varchar(64)` | 是 |  | 地址-省 |
| `address_city` | `varchar(64)` | 是 |  | 地址-市 |
| `address_district` | `varchar(64)` | 是 |  | 地址-区/县 |
| `address_street` | `varchar(255)` | 是 |  | 地址-街道/详细地址 |
| `address_json` | `varchar(2000)` | 是 |  | 地址扩展 JSON |
| `status_enum` | `varchar(255)` | 否 |  | 人员状态（ACTIVE / INACTIVE / DISCARDED） |
| `active_flag` | `bool` | 否 | true | 是否启用（status_enum == ACTIVE 时为 true） |
| `bus_no` | `varchar(64)` | 是 |  | 院内工号/业务编号 |
| `yb_no` | `varchar(64)` | 是 |  | 医保人员编码 |
| `user_id` | `int8` | 否 |  | 关联平台用户主键（与 id 独立，无库表外键） |
| `org_id` | `int8` | 是 |  | 默认登录科室/当前工作科室（Organization 主键） |
| `dr_profttl_code` | `int4` | 是 |  | 职称编码 |
| `phar_prac_cert_no` | `varchar(64)` | 是 |  | 医师/药师执业资格证编号 |
| `prsc_dr_cert_code` | `varchar(64)` | 是 |  | 执业证件类型编码 |
| `signature` | `text` | 是 |  | 医生签名图片 Base64（可含 data:image/*;base64, 前缀） |
| `kpd_code` | `varchar(64)` | 是 |  | 开票点编码 |
| `pos_no` | `varchar(64)` | 是 |  | POS 机终端编号 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
