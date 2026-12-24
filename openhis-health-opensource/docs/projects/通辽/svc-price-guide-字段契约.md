# `yb_tongliao_svc_price_guide_item` 字段契约

## 合并键

`(tenant_id, org_id, source_batch, item_kind, guide_seq, surcharge_text, extension_text)`  
空串视为无加收/扩展。重导覆盖未 `PROMOTED` 行。

## 双源

| 字段组 | 主来源 | 说明 |
|--------|--------|------|
| 立项序号/名称/加收/扩展/单位 | 映射 xlsx | 扁平化主/加收/扩展 |
| `yb_*` / `nhc_*` / `nmg_legacy_*` | 映射 xlsx | JSON 数组文本；`primary_yb_no`=同主项目医保码首个 |
| `service_output` / `price_composition` / `pricing_note` | 立项指南 PDF | 按 batch+seq/name 合并 |
| 分类/类型/财务/价 | 人工或规则充实 | 齐套后方可 READY |

## `item_kind`

| 值 | 含义 | `display_name` |
|----|------|----------------|
| `MAIN` | 主项目 | `guide_name` |
| `SURCHARGE` | 加收 | `guide_name-surcharge_text` |
| `EXTENSION` | 扩展 | `guide_name-extension_text` |

## 状态

| 字段 | 取值 |
|------|------|
| `map_status` | `MAPPED` / `MAP_ONLY` / `PDF_ONLY` |
| `guide_status` | `ENRICHED` / `MAP_ONLY` |
| `promote_status` | `PENDING` / `READY` / `PROMOTED` / `SKIPPED` |

## 晋升 → 诊疗目录导入 16 列

| 导入列 | 候选表字段 |
|--------|------------|
| 诊疗名称 | `display_name` |
| 目录分类 | `category_code`（术语码，充实后） |
| 业务类型 | `type_enum` |
| 销售/计价单位 | `package_unit_code` |
| 财务类型 | `finance_type_code` |
| 成本/零售/最高零售价 | `cost_price` / `retail_price` / `limit_price` |
| 医保标志 | 有 `primary_yb_no` 则是 |
| 医保编号 | `primary_yb_no` |
| 院内旧编码 | `nmg_legacy_codes` 首个或拼接 |
| 描述 | `服务产出`+`计价说明` 摘要 |
