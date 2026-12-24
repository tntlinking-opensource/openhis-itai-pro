# DOC-DRIFT 登记簿

> 文档↔代码暂时不一致时**必须**登记；关闭后把该行删掉或标 `已关闭`。  
> 规则：`.cursor/skills/文档代码一致性/SKILL.md`

| 日期 | 聚合/范围 | 模式 A/B | 漂移项 | 计划关闭 | 状态 |
|------|-----------|----------|--------|----------|------|
| 2026-09-23 | 10 个 stub DM | B | 已扩 **minimal canonical** 九章 + 方法附录 | 2026-09-24 | **已关闭**（`maturity: minimal`；升 full 另开） |
| 2026-09-23 | 全库旧路径 | — | `cmmi3ddd` / `zxplat` / `health/DomainModel` | 2026-09-23 | **已关闭** |
| 2026-09-23 | DomainService↔DM 方法白名单 | B | 全库附录 + 复跑 | 2026-09-23 | **已关闭**（Drift=0） |
| 2026-09-23 | QueryService 偏薄 | B | 附录 Query 表 | 2026-09-23 | **已关闭** |
| 2026-09-24 | L1 聚合说明铺开 | B | 非打样聚合 minimal L1；BC 页改索引 | 2026-09-24 | **已关闭** |
| 2026-09-24 | stub→full 九章细规 | A/B | `maturity: minimal` → `full`（`####` 方法条目） | 按需 | 开放 |
| 2026-09-24 | SRS 待迁 | — | 1 处「SRS 待迁」占位 | 文档 Wave | 开放 |
| 2026-09-24 | M33 miniapp AS-PEIS IF / 00 whale 残留 / Auth 路由 | B | AS 方法名对齐代码；清洗 `whale-*`；删幽灵 `deployment.mode` | 2026-09-24 | **已关闭** |
| 2026-09-24 | M34 pacs-imaging 包名/00–04/AS 断链/PortImpl | B | `plugin.pacsimaging`；无 bridge；PortImpl 落点；notify/mwl 配置 | 2026-09-24 | **已关闭** |
| 2026-09-24 | M33 DomainModel-SDD §4/§5.1 / PractitionerBinding 无独立 DM | B | AUTH SDD 字段+方法块；DM-MAP-004 + SDD；MAP-001～003 §4 | 2026-09-24 | **已关闭** |
| 2026-09-24 | M33/M34 L1 DomainService「关键写方法」表 | B | MapAuth / ImagingStudy / Media / ViewerEndpoint L1 补方法表 | 2026-09-24 | **已关闭** |
| 2026-10-07 | AS-IP-DOR-012 住院手术/麻醉开立 | B | 业务口径与代码已落地（`InpatientDoctorStationSurgeryAnesthAppService` / IF-IP-SUR-*）；**尚无正式 AS/AS-SDD 成稿**；对齐专题口径 **v0.35**（含 **v0.34** 麻醉医师池=`ROLE_ANESTHETIST`∪住院出诊 `ROLE_DOCTOR`+拼音；**BR-IP-SUR-REVOKE-001**；签发后护士站只读可见手术）及 v0.28：开立禁止附加；术前嘱托 basedOn 术式；麻醉平级；关联仅麻醉→手术。写正式 AS 时对齐 | 用户明示写 AS 时补全 | 开放 |
| 2026-10-08 | AS-IP-NUR-003/004 护士站类型列 | B | `orderKindDisplay` 目录类目回显 | — | **已关闭**（AS v1.25 / AS-SDD v1.3.19） |
| 2026-11-02 | custom/ChargeDiscountConfig · DM-CUS-016 | B | 领域 Java/Query 命中已按套餐 `bus_no` 隔离（BR-CDC-005）；**尚无** `docs/领域/DomainModel/DM-CUS-016*.md` / SDD 成稿；本轮收银契约已回写 **AS-OP-FIN-002 v1.55 · BR-OPC-028**、**AS-IP-FIN-003 v1.36 · BR-IP-STL-021** | 用户明示写 DM-CUS-016 时补九章 | 开放 |
| 2026-11-30 | AS-FIN-PRC-001 / DM-WKF-004 / DM-CUS-011 | B | 诊疗调价：`listUnsignedDraftsByActivityId`；IF `abandonClinicalUnsignedDrafts`；预检 tip+`confirmAbandonAllowed`（原 BR-PRC-SUB-003 诊疗仅硬拦草率文案；v0.12 曾废止诊疗随单废弃） | 用户明示回写 AS/DM 时关 | 开放 |
| 2026-12-08 | chs-jilin `YbInpatientFeeUpload*` / 预结编排 | B | 代码已：指纹不一致→**差量 2302**（全撤升级 `0000`）；`listByChargeItemIds`；`markSettled*`/`markRevoked*` 批量 `IN`+`saveAll`。L1 类型卡仍写「指纹不一致→0000」、Query 卡缺 `listByChargeItemIds`；`04-住院医保结算-详细设计` 未跟差量策略 | 用户明示回写模块 L1/详细设计时关 | 开放 |

明细：`plans/audit/pkg-doc-code-report.md` · 复跑：`pwsh tools/check-domain-doc-sync.ps1`
