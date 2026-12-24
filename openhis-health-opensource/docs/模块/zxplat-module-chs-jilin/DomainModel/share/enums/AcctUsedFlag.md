---
doc_type: type_card
---

# AcctUsedFlag

| 项 | 值 |
|----|-----|
| 源码 | `com.zxplat.plugin.chs.domain.share.enums.AcctUsedFlag` |
| 路径 | `zxplat-plugin/zxplat-module-chs-jilin/module-chs-jilin-domain/src/main/java/com/zxplat/plugin/chs/domain/share/enums/AcctUsedFlag.java` |
| 分层 | enums |


## 说明

结算报文字段 `acct_used_flag`（个人账户 / 医保钱包使用标志）。用于 2206/2207/2303/2304。

| code | 常量 | 含义（吉林钱包共济扩码） |
|------|------|--------------------------|
| `0` | `NO` | 不使用（省外：个账与钱包都不用） |
| `1` | `YES` | 使用个账（省内默认；省外：只使用个人账户） |
| `2` | `WALLET` | 只使用钱包（仅省外参保省内就医） |
| `3` | `BOTH` | 钱包与个人账户都使用（仅省外；预结算出站默认放开） |

解析策略见 `AcctUsedFlagPolicy`：

- 主线 `JlWalletAcctUsedFlagPolicy`（`ChsAcctUsedFlagConfiguration` `@ConditionalOnMissingBean`）
- 省外：空或历史默认 `1` → 出站 `3`；显式 `0` 不升；回执反推时双无支出保持出站标志
- 院点覆盖：仅国基 `H22010202493LegacyBinaryAcctUsedFlagPolicy` 仍只走 0/1（删 Bean 即回落主线）；**红旗已删覆盖，走主线钱包 2/3**

## 导航

- **领域索引**：[说明.md](../../说明.md)
