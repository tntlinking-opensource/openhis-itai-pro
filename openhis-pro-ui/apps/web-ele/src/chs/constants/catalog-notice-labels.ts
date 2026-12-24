/**
 * 医保文件（目录通知）列表展示文案：种类 / 品类 / 动作。
 * 存储与接口仍用英文枚举码，仅 UI 转中文。
 */

const DOC_KIND_LABELS: Record<string, string> = {
  CATALOG_DELTA: '目录增减废',
  PAYMENT_MAP: '支付对照',
};

const CATEGORY_LABELS: Record<string, string> = {
  DRUG: '药品',
  SERVICE: '服务',
  SERVICE_F: 'F服务',
  DEVICE: '耗材',
  FORMULA: '配方颗粒',
  HERBAL: '饮片',
  PREP: '制剂',
  OTHER: '其他',
};

const ACTION_LABELS: Record<string, string> = {
  ADD: '新增',
  STOP: '停用',
  MODIFY: '变更',
  PROVINCE_MODIFY: '省变更',
  SET_PAY_CLASS: '支付对照',
  UNKNOWN: '未知',
};

/** 种类筛选（含「全部」） */
export const NOTICE_DOC_KIND_FILTER_OPTIONS = [
  { label: '全部', value: '' },
  { label: '目录增减废', value: 'CATALOG_DELTA' },
  { label: '支付对照', value: 'PAYMENT_MAP' },
];

/** 品类筛选（含「全部」） */
export const NOTICE_CATEGORY_FILTER_OPTIONS = [
  { label: '全部', value: '' },
  { label: '药品', value: 'DRUG' },
  { label: '服务', value: 'SERVICE' },
  { label: 'F服务', value: 'SERVICE_F' },
  { label: '耗材', value: 'DEVICE' },
  { label: '配方颗粒', value: 'FORMULA' },
  { label: '饮片', value: 'HERBAL' },
  { label: '制剂', value: 'PREP' },
  { label: '其他', value: 'OTHER' },
];

export function formatNoticeDocKind(code?: string | null): string {
  if (code == null || code === '') return '—';
  return DOC_KIND_LABELS[code] ?? code;
}

export function formatNoticeCategory(code?: string | null): string {
  if (code == null || code === '') return '—';
  return CATEGORY_LABELS[code] ?? code;
}

export function formatNoticeAction(code?: string | null): string {
  if (code == null || code === '') return '—';
  return ACTION_LABELS[code] ?? code;
}

const APPLY_STATUS_LABELS: Record<string, string> = {
  NOT_APPLIED: '未应用',
  APPLYING: '应用中',
  PARTIAL: '部分应用',
  APPLIED: '已应用',
  REVOKED: '已撤销',
};

export function formatNoticeApplyStatus(code?: string | null): string {
  if (code == null || code === '') return '—';
  return APPLY_STATUS_LABELS[code] ?? code;
}

const TODO_TYPE_LABELS: Record<string, string> = {
  STOP: '停用',
  PAY_CLASS: '支付类别',
};

const TODO_STATUS_LABELS: Record<string, string> = {
  OPEN: '待处理',
  CLOSED: '已关闭',
};

/** 催办待办类型（STOP / PAY_CLASS） */
export function formatNoticeTodoType(code?: string | null): string {
  if (code == null || code === '') return '—';
  const key = String(code).trim().toUpperCase();
  return TODO_TYPE_LABELS[key] ?? code;
}

/** 催办待办状态（OPEN / CLOSED） */
export function formatNoticeTodoStatus(code?: string | null): string {
  if (code == null || code === '') return '—';
  const key = String(code).trim().toUpperCase();
  return TODO_STATUS_LABELS[key] ?? code;
}

/**
 * 扫描行动作汇总：新增 n / 停用 n / …
 * 仅展示计数 > 0 的段；全 0 时显示「—」。
 */
export function formatNoticeActionSummary(row: {
  addCount?: number | null;
  stopCount?: number | null;
  modifyCount?: number | null;
  setPayClassCount?: number | null;
}): string {
  const parts: string[] = [];
  const add = Number(row.addCount ?? 0);
  const stop = Number(row.stopCount ?? 0);
  const modify = Number(row.modifyCount ?? 0);
  const pay = Number(row.setPayClassCount ?? 0);
  if (add > 0) parts.push(`新增${add}`);
  if (stop > 0) parts.push(`停用${stop}`);
  if (modify > 0) parts.push(`变更${modify}`);
  if (pay > 0) parts.push(`对照${pay}`);
  if (parts.length === 0) return '—';
  return parts.join('/');
}

/** 应用预览表格：按行动作与编码生成业务可读说明（与后端估算口径一致，不含技术术语）。 */
export function formatNoticeApplyEffectPreview(row: {
  action?: string | null;
  hilistCode?: string | null;
  projectCode?: string | null;
  chrgitmLv?: string | null;
}): string {
  const action = String(row.action ?? '')
    .trim()
    .toUpperCase();
  const hilist = String(row.hilistCode ?? '').trim();
  const project = String(row.projectCode ?? '').trim();
  const lv = String(row.chrgitmLv ?? '').trim();

  const lvLabel =
    lv === '1' ? '甲类' : lv === '2' ? '乙类' : lv === '3' ? '丙类（自费）' : '';

  if (action === 'STOP') {
    if (hilist) return '在国家目录中标记该医保编码为停用';
    if (project) return '按项目代码：已对照医保码则停用；未对照则进入待对照后再处理';
    return '缺少编码，应用时将跳过';
  }
  if (action === 'ADD') {
    if (hilist) return '新增或更新国家目录信息（原先已停用的项目不会自动启用）';
    if (project) return '按项目代码登记新增，待与医保编码对照（不自动生成国家码）';
    return '缺少编码，应用时将跳过';
  }
  if (action === 'MODIFY' || action === 'PROVINCE_MODIFY') {
    if (hilist) return '按医保编码更新目录信息（已停用项目保持停用）';
    if (project) return '按项目代码：已对照则更新目录；未对照则进入待对照';
    return '缺少编码，应用时将跳过';
  }
  if (action === 'SET_PAY_CLASS') {
    const lvPart = lvLabel ? `，支付类别设为${lvLabel}` : '';
    if (hilist || project) {
      return `更新医保支付类别${lvPart}，并回写院内收费等级与未收费明细`;
    }
    return '缺少编码，应用时将跳过';
  }
  if (!action) return '—';
  return '未知动作，应用时将跳过';
}
