# cus_order_template

| 项 | 说明 |
|----|------|
| 表名 | `cus_order_template` |
| 域 | 自定义（CUS） |
| 说明 | 自定义 order template |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 23 |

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
| `object_id` | `int8` | 否 |  | 组套模板头聚合根 |
| `binding_enum` | `varchar(255)` | 否 |  | 绑定类型（个人/科室/全院） |
| `scene_enum` | `varchar(255)` | 否 |  | 适用场景（门诊/住院/通用） |
| `template_code` | `varchar(255)` | 是 |  | 模板编码（可空，非空时建议唯一） |
| `name` | `varchar(255)` | 否 |  | 模板名称 |
| `description` | `varchar(255)` | 是 |  | 描述 |
| `sort_weight` | `int4` | 是 |  | 列表排序权重（同层级内升序；数值越小越靠前） |
| `status_enum` | `varchar(255)` | 否 |  | 状态（草稿/启用/停用） |
| `remark` | `varchar(255)` | 是 |  | 备注 |
| `template_kind_enum` | `varchar(255)` | 否 | 'GENERAL' | 组套种类（GENERAL/TCM/PRICING） |
| `default_chinese_herbs_dose_quantity` | `numeric(18, 2)` | 是 |  | TCM 组套默认中药付数 |
| `default_suffering_flag` | `bool` | 是 |  | TCM 组套默认代煎标志 |
| `template_source_enum` | `varchar(255)` | 否 | 'MAINTAINED' | 模板来源（MAINTAINED=维护组套，FROM_ADVICE=医嘱模板/开嘱另存） |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
