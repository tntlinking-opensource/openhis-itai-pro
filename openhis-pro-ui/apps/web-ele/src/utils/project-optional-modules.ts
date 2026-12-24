/**
 * 院点可选扩展模块 UI 开关（L0）。
 *
 * 在院点目录下的 .env.development / .env.production 设 VITE_ENABLE_xxx=false 关闭；
 * 未配置时默认开启（朝阳等已装配院点）。
 */

function envEnabled(key: string, defaultEnabled = true): boolean {
  const raw = String((import.meta.env as Record<string, string | undefined>)[key] ?? '').trim();
  if (!raw) {
    return defaultEnabled;
  }
  const normalized = raw.toLowerCase();
  return normalized !== 'false' && normalized !== '0';
}

/** 码上放心：页内入口（状态条 / 拉单）+ 扫码箱码展开；false 时不调 msfx、无相关校验提示 */
/** Opensource: mashangfangxin UI always off. */
export function isMsfxUiEnabled(): boolean {
  return false;
}

/** 博思电子发票（菜单页 / 收费窗面板 / 待补偿铃铛） */
export function isEinvoiceUiEnabled(): boolean {
  return envEnabled('VITE_ENABLE_EINVOICE');
}

/** 银联扫码支付渠道与银联收单页 */
export function isUnionPayUiEnabled(): boolean {
  return envEnabled('VITE_ENABLE_UNIONPAY');
}

/** 工伤备案 / 工伤对账等 */
export function isWorkInjuryUiEnabled(): boolean {
  return envEnabled('VITE_ENABLE_WORK_INJURY');
}

/** 校医院 / 团检 Campus 拉取 */
export function isCampusUiEnabled(): boolean {
  return envEnabled('VITE_ENABLE_CAMPUS');
}

/**
 * 吉林本地化月清算（3203A/3204A/3205A/3206A）。
 * 通辽等仅国标 3201/3202 的院点设 {@code VITE_ENABLE_CHS_JILIN_CLEAR=false}。
 */
export function isChsJilinClearUiEnabled(): boolean {
  return envEnabled('VITE_ENABLE_CHS_JILIN_CLEAR');
}

/**
 * 医保省别变体：`jilin` | `tongliao`（院点 `.env` 的 {@code VITE_CHS_VARIANT}）。
 * 未配置时默认 jilin（历史主线）；禁止用定点编码硬编码判断。
 *
 * <p>须<strong>静态</strong>读 {@code import.meta.env.VITE_CHS_VARIANT}，否则 Vite 可能不注入该键，
 * 通辽院点会误落吉林菜单（4104）。</p>
 */
export function resolveChsVariant(): 'jilin' | 'tongliao' {
  const raw = String(import.meta.env.VITE_CHS_VARIANT ?? '')
    .trim()
    .toLowerCase();
  if (raw === 'tongliao' || raw === 'neimeng' || raw === 'nm') {
    return 'tongliao';
  }
  return 'jilin';
}

/** 通辽/内蒙古医保 UI（病案查询挂 3604–07） */
export function isChsTongliaoUi(): boolean {
  return resolveChsVariant() === 'tongliao';
}

/** 吉林医保 UI（病案查询挂 4104） */
export function isChsJilinUi(): boolean {
  return resolveChsVariant() === 'jilin';
}

/**
 * 门诊医生站电子处方 / 处方流转（国家医保电子处方）。
 * 院点装配后端 `-Pwith-elep` 后开 {@code VITE_ENABLE_ELEP=true}；默认关，避免未装包院点 404。
 */
export function isElepUiEnabled(): boolean {
  return envEnabled('VITE_ENABLE_ELEP', false);
}
