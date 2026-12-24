# wkf_activity_definition

| 项 | 说明 |
|----|------|
| 表名 | `wkf_activity_definition` |
| 域 | 工作流与供应（WKF） |
| 说明 | 工作流 activity definition |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 40 |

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
| `category_code` | `varchar(255)` | 否 |  | 诊疗项目定义聚合根 |
| `bus_no` | `varchar(255)` | 否 |  | 业务编码（全局唯一） |
| `name` | `varchar(255)` | 否 |  | 项目名称 |
| `py_str` | `varchar(255)` | 是 |  | 拼音检索码 |
| `wb_str` | `varchar(255)` | 是 |  | 五笔检索码 |
| `package_unit_code` | `varchar(255)` | 是 |  | 销售/计价单位编码 |
| `type_enum` | `varchar(255)` | 否 |  | 诊疗类型枚举编码 |
| `status_enum` | `varchar(255)` | 否 |  | 发布状态枚举编码 |
| `description_text` | `varchar(255)` | 是 |  | 说明文本 |
| `body_site_code` | `varchar(255)` | 是 |  | 身体部位编码 |
| `specimen_code` | `varchar(255)` | 是 |  | 标本编码 |
| `org_id` | `int8` | 是 |  | 所属机构标识 |
| `location_id` | `int8` | 是 |  | 位置标识 |
| `rule_id` | `int4` | 是 |  | 计费规则标识 |
| `pricing_flag` | `bool` | 是 |  | 划价标记 |
| `yb_flag` | `bool` | 是 |  | 医保标记 |
| `yb_no` | `varchar(255)` | 是 |  | 医保编码 |
| `yb_match_flag` | `bool` | 是 |  | 医保对码标记 |
| `chrgitm_lv` | `int4` | 是 |  | 医保收费等级 |
| `mr_settlement_type_code` | `varchar(255)` | 是 |  | 病案结算类型（术语 mr_settlement_type_code） |
| `children_json` | `varchar(255)` | 是 |  | 子项 JSON 快照 |
| `children_flag` | `bool` | 是 |  | 子项标记（需与子项子表事实一致） |
| `activity_version` | `varchar(255)` | 是 |  | 诊疗项目业务版本（非乐观锁 version） |
| `merchandise_name` | `varchar(255)` | 是 |  | 商品名称（可与项目名称分列维护） |
| `merchandise_py_str` | `varchar(255)` | 是 |  | 商品名拼音检索码 |
| `merchandise_wb_str` | `varchar(255)` | 是 |  | 商品名五笔检索码 |
| `def_encounter_unit_code` | `varchar(255)` | 是 |  | 默认门诊/就诊单位编码 |
| `def_inhospital_unit_code` | `varchar(255)` | 是 |  | 默认住院单位编码 |
| `permitted_gender_enum` | `varchar(32)` | 否 | 'BOTH' | 适用性别：BOTH不限 / MALE男 / FEMALE女（体检登记展开可过滤） |
| `sort_order` | `int4` | 是 |  | 目录展示顺序（数值越小越靠前；可空） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
