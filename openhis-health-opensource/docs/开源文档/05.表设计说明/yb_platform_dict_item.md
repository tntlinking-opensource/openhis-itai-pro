# yb_platform_dict_item

| 项 | 说明 |
|----|------|
| 表名 | `yb_platform_dict_item` |
| 域 | 医保（YB） |
| 说明 | 1901 平台字典镜像（医保区划 INSUPLC_ADMDVS 等） |
| 上级 | [05-数据库设计说明](../05-数据库设计说明.md) · [表目录](./README.md) |
| 字段数 | 20 |

---

## 字段一览

| 字段 | 类型 | 可空 | 默认 | 说明 |
|------|------|------|------|------|
| `id` | `BIGINT` | 否 |  | 主键 |
| `tenant_id` | `BIGINT` | 否 |  | 租户标识 |
| `dict_type` | `VARCHAR(30)` | 否 |  | 1901 type，医保区划默认 INSUPLC_ADMDVS |
| `dict_value` | `VARCHAR(20)` | 否 |  | 1901 value，如 220100 |
| `dict_label` | `VARCHAR(200)` | 否 |  | 1901 label，展示地名 |
| `parent_value` | `VARCHAR(20)` | 是 |  | 父级值 |
| `sort_order` | `INTEGER` | 是 |  | 排序号 |
| `vali_flag` | `VARCHAR(3)` | 是 |  | vali标志位 |
| `platform_version` | `BIGINT` | 是 |  | 平台版本 |
| `query_admdvs` | `VARCHAR(6)` | 是 |  | 查询admdvs |
| `source_contract_id` | `BIGINT` | 是 |  | 来源合同标识 |
| `synced_at` | `TIMESTAMPTZ` | 否 |  | synced时间 |
| `created_at` | `TIMESTAMPTZ` | 否 |  | 创建时间 |
| `updated_at` | `TIMESTAMPTZ` | 是 |  | 最后更新时间 |
| `created_by` | `BIGINT` | 是 |  | 创建人 |
| `updated_by` | `BIGINT` | 是 |  | 最后更新人 |
| `is_deleted` | `BOOLEAN` | 否 | FALSE | 软删标记 |
| `deleted_at` | `TIMESTAMPTZ` | 是 |  | 删除时间 |
| `deleted_by` | `BIGINT` | 是 |  | 删除人 |
| `version` | `INTEGER` | 否 | 0 | 乐观锁版本号 |

## 备注

- 字段来自当前仓库 Flyway DDL；后续 `ADD COLUMN` 已合并。
- 枚举列存的是枚举 code，合法取值以对应枚举类型为准。
- 本页只链到本开源文档目录。
