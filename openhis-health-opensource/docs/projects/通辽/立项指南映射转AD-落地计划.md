# 立项指南映射 → AD 落地计划

> **读者**：通辽院点实施（永兴）  
> **原料**：[`nmg-ylfwjg-mapping-39批`](./nmg-ylfwjg-mapping-39批)、[`nmg-files`](./nmg-files)  
> **中间表**：`yb_tongliao_svc_price_guide_item`（chs-tongliao Flyway）  
> **版本**：v1.0 · 2026-10-26

## 目标

双源灌入通辽专属候选表后，补齐分类/单位/零售价，再晋升为院内 `ActivityDefinition` + `ChargeItemDefinition`。

## 阶段

| Phase | 交付 | 状态 |
|-------|------|------|
| P0 | 本文件 + [批次注册表](./svc-price-guide-batch-registry.json) + [字段契约](./svc-price-guide-字段契约.md) | ✅ |
| P1 | Flyway V4 + 实体/枚举/仓储 | ✅ |
| P2 | `scripts/tongliao/load_svc_price_guide.py` → 2812 行 JSONL + load/diff 报告 | ✅（离线产物；库内 upsert 待院点执行） |
| P3 | `YbTongliaoSvcPriceGuidePromoteSupport` + 导入预览 CSV；缺价保持 PENDING | ✅（真晋升待补零售价） |
| P4 | H15050200021 抽样验收 | ⏳ 待 Flyway V4 + 补价后执行 |

## 已决

| ID | 决策 |
|----|------|
| D1 | 表名 `yb_tongliao_svc_price_guide_item`，模块 `chs_tongliao` |
| D2 | 建项粒度：主/加收/扩展各一行候选 → 各一条 AD |
| D3 | 以映射 xlsx 为主键；PDF 回填内涵；缺 PDF=`MAP_ONLY` |
| D4 | 无零售价不可 READY/晋升；不臆造价 |
| D5 | 晋升首期：导出对齐 `ServiceCatalogImportConstants` 16 列，走现有诊疗目录导入 |

## 门禁摘要

- **P2**：39 文件可解析；诊查/呼吸 PDF 合并后样例内涵非空；产出 `load_report`/`diff_report`
- **P3**：缺价不可进导入文件 READY 集；已晋升幂等
- **P4**：院点库抽样 AD.`yb_no` 与描述旧码正确

## P2 实测（2026-10-26）

- 全量 **2812** 候选行（主/加收/扩展扁平化），`errors=0`
- PDF  enrichment：诊查 56 行、呼吸 72 行（`guide_status=ENRICHED`）
- READY=0（原料无零售价，符合预期）
- 产物目录：[`svc-price-guide-out`](./svc-price-guide-out/)（jsonl/大 CSV 本地生成，见目录内 `.gitignore`）

## P4 验收清单（院点）

1. 启动带 `-Pwith-chs-tongliao`，确认 Flyway `chs_tongliao` 执行到 **V4**
2. 用 `jsonl_to_sql_upsert.py --tenant-id --org-id` 或后续 API 灌入候选表（注意替换雪花 id）
3. 对「综合诊查」抽样补 `retail_price` + 术语码 → READY
4. 导出/填入诊疗目录导入模板 → 导入后查 `wkf_activity_definition` / CID / `yb_no`
5. 重导 JSONL 不产生重复 PROMOTED

## 产品内置 AD（写死 bus_no，不经 39 批晋升主路径）

| bus_no | 显示名 | 国家码 | 院点 Flyway | 候选表种子 |
|--------|--------|--------|-------------|------------|
| `AD99000001` | 皮试检查 | `001204000010300` | `project-H15050200021` **V4** | chs_tongliao **V6** |
| `AD99000002` | 代煎中药 | `004800000040000` | **V5** + CID 5 元 | chs_tongliao **V7** |
| `AD99000003` | 采血费 | `001204000020100` | **V5** + CID 5 元 | chs_tongliao **V7** |

导入样例（手工/对照）：[`svc-price-guide-out/builtin_activity_definitions_import.csv`](./svc-price-guide-out/builtin_activity_definitions_import.csv)

## 老系统收费项目 → 导入模板（院点主路径）

脚本：`scripts/tongliao/legacy_charge_to_service_catalog_import.py`  
产出：[`project-H15050200021/老系统数据/out/诊疗目录导入_来自收费项目_v1.xlsx`](../project-H15050200021/老系统数据/out/诊疗目录导入_来自收费项目_v1.xlsx)  
口径：跳过内置采血/煎药；挂号费进 AD；单位人工补（见 out/README）。

## 相关路径

| 产物 | 路径 |
|------|------|
| DDL | `module-chs-tongliao-starter/.../db/migration/chs_tongliao/V4__yb_tongliao_svc_price_guide_item.sql` |
| 脚本 | `ZXPlat/scripts/tongliao/` |
| 导入契约 | `ServiceCatalogImportConstants`（core） |
