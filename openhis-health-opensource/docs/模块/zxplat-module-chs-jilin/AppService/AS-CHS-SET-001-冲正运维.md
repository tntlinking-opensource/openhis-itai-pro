# 冲正运维 · 应用服务设计（AS）

> **页面边界**：医保办按时间窗浏览规范可冲正原交易，勾选后发起 【2601】。**在内** 清单查询与人工冲正 IF；**在外** 收银落账后自动 2601、收费失败补偿 2601、2208/2305 正常撤销。
>
> **编码**：AS-CHS-SET-001 · **版本**：v0.1 · **日期**：2026-10-27  
> **实现**：`InsuranceSettlementCorrectionAppService` · bridge `Op2601Invoker`

---

## 1. 目标与边界

| 维度 | 说明 |
|------|------|
| **在内** | 可冲正 invoke 清单分页；按 invokeLogId 批量 2601 |
| **在外** | 落账钩子自动冲正；门诊 `correctSettleTransaction`；正常 2208/2305 退费撤销 |
| **可冲正 oinfno** | 2102 / 2207 / 2208 / 2304 / 2305 / 2401 |
| **路由** | `/chs/settlement-correction` · `/api/app/insuranceSettlementCorrection/*` |
| **菜单** | health Flyway **V13** · `Navigation.ChsSettlementCorrection` |

## 2. 接口概览

| IF 编号 | 语义 | HTTP 方法 |
|---------|------|-----------|
| IF-CHS-SET-C-01 | 可冲正清单分页 | `queryCorrectablePage` |
| IF-CHS-SET-C-02 | 按调用日志批量冲正 | `correctByInvokeLogIds` |

## 3. 关键业务规则

| 规则 | 说明 |
|------|------|
| 时间窗 | `createdFrom`/`createdTo` 必填；最长 31 天 |
| 可勾选 | 有 msgid、契约号、可解析 psn_no；未冲正；结算回执非 REVOKED |
| 批量上限 | 单次最多 20 笔；单条失败不阻断其余 |
| 本地同态 | 平台 2601 成功后走既有 correction 审计 + 结算软删/桥表 REVOKED |
| 风险 | 原交易平台成功时 UI 提示；须二次确认 |

## 4. 关联

- AppService：`InsuranceSettlementCorrectionAppService`
- Domain：`ManualSettlementCorrectionCommandFactory` · `SettlementCorrectInvoker`
- Bridge：`Op2601Invoker`
- 前端：`chs/settlement-correction` · API `chs/api/settlement-correction.ts`
- 交互：[02-交互说明.md](../02-交互说明.md)
