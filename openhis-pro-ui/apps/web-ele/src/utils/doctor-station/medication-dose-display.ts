/**
 * 西药单次剂量展示：优先用结构化数量按开立口径重拼；
 * 缺数量时再回落后端 dosageDisplay。
 * 最小单位为主，括号内附计量单位；单位一致时不拼括号。
 * 输液（injectFlag）：一律主显计量单位（如 250ml），禁止「一次1瓶 / 0.1瓶」。
 * 小数位：计量（剂量单位）展示 3 位，恰好 .000 时不展示小数；
 * 最小单位（拆零）默认两位观感，超过两位的有效小数才展开至最多 6 位并去尾零。
 * 列表/收起摘要在剂量段后保留「/次」。
 * 长期药剂量位见 formatLongTermMedicationDoseLine（单次 + 日总量）。
 * 首日用量见 formatFirstDoseDisplay / appendFirstDoseToDoseLine（BR-IP-ORD-030）。
 * 数量统一阿拉伯数字；计量单位「毫升」展示为 ml。
 */

import {
  resolveMedicationSplitQtyInputPrecision,
  roundMedicationDoseDisplayQty,
  roundMedicationSplitQty,
} from '#/utils/doctor-station/medication-unit-band-query';

export { resolveMedicationSplitQtyInputPrecision };

export interface MedicationDoseDisplayParts {
  /** 后端已拼好的单次剂量展示串（仅缺结构化数量时回落） */
  dosageDisplay?: null | string;
  /** 计量侧数量 */
  dose?: null | number | string;
  doseUnitCode?: null | string;
  doseUnitName?: null | string;
  /** 最小/拆零侧数量 */
  splitDose?: null | number | string;
  splitDoseUnitCode?: null | string;
  splitDoseUnitName?: null | string;
  /**
   * 目录输液标记（与后端 injectFlag 同源）；
   * 为 true 时一律主显计量单位。
   */
  injectFlag?: boolean | null;
}

/** 首日/首次用量展示入参（仅长期有值时拼「首日…」） */
export interface MedicationFirstDoseDisplayParts {
  /** 首日用量数值 */
  firstDose?: null | number | string;
  /** 首日用量单位编码（无展示名时回落） */
  firstDoseUnitCode?: null | string;
  /** 首日用量单位展示名 */
  firstDoseUnitName?: null | string;
}

export interface MedicationDoseSummaryOptions extends MedicationDoseDisplayParts {
  /** 总量（请求数量） */
  quantity?: null | number | string;
  unitCode?: null | string;
  unitName?: null | string;
  /** 是否拼接「共X单位」；默认 true */
  includeTotal?: boolean;
  /** 总量单位展示名解析（缺省用 unitName/unitCode） */
  resolveTotalUnitLabel?: (unitName?: null | string, unitCode?: null | string) => string;
  /** 首日用量（可选；有值时追加「，首日…」） */
  firstDose?: null | number | string;
  firstDoseUnitCode?: null | string;
  firstDoseUnitName?: null | string;
}

function trimText(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  return String(value).trim();
}

/** 解析正数数量；非法则 undefined。 */
function parsePositiveQty(value: unknown): number | undefined {
  if (value === null || value === undefined || trimText(value) === '') {
    return undefined;
  }
  const n = Number(value);
  if (!Number.isFinite(n) || n < 0) {
    return undefined;
  }
  return n;
}

/** 计量（剂量单位）展示串：3 位小数；小数全为 0 时只留整数。 */
export function formatDoseQtyDisplayText(value: unknown): string {
  const n = parsePositiveQty(value);
  if (n === undefined) {
    return '';
  }
  const text = roundMedicationDoseDisplayQty(n).toFixed(3);
  if (text.endsWith('.000')) {
    return text.slice(0, -4);
  }
  return text;
}

/**
 * 最小单位展示串：常规两位去尾零（与旧版无感）；
 * 仅当 6 位落库值无法用两位表达时才展开（最多 6 位去尾零）。
 */
export function formatSplitQtyDisplayText(value: unknown): string {
  const n = parsePositiveQty(value);
  if (n === undefined) {
    return '';
  }
  const rounded = roundMedicationSplitQty(n);
  const precision = resolveMedicationSplitQtyInputPrecision(rounded);
  return String(Number(rounded.toFixed(precision)));
}

/** 计量单位与最小单位是否同一：优先比 code，缺则比展示名 */
export function isSameMedicationDoseUnit(
  doseUnitCode?: null | string,
  doseUnitName?: null | string,
  splitUnitCode?: null | string,
  splitUnitName?: null | string,
): boolean {
  const doseCode = trimText(doseUnitCode);
  const splitCode = trimText(splitUnitCode);
  if (doseCode && splitCode) {
    return doseCode === splitCode;
  }
  const doseName = trimText(doseUnitName);
  const splitName = trimText(splitUnitName);
  if (doseName && splitName) {
    return doseName === splitName;
  }
  return false;
}

/**
 * 单次剂量主文案：有结构化数量时按拆零动态位 / 计量展示 3 位重拼；
 * 否则回落 dosageDisplay。
 */
export function formatMedicationDoseDisplay(parts: MedicationDoseDisplayParts): string {
  const doseQtyText = formatDoseQtyDisplayText(parts.dose);
  const doseUnit =
    normalizeDoseDisplayUnit(trimText(parts.doseUnitName)) || trimText(parts.doseUnitCode);
  const dosePart = doseQtyText ? (doseUnit ? `${doseQtyText}${doseUnit}` : doseQtyText) : '';

  const splitQtyText = formatSplitQtyDisplayText(parts.splitDose);
  const splitUnit =
    normalizeDoseDisplayUnit(trimText(parts.splitDoseUnitName)) ||
    trimText(parts.splitDoseUnitCode);
  const splitPart = splitQtyText ? (splitUnit ? `${splitQtyText}${splitUnit}` : splitQtyText) : '';

  if (splitPart || dosePart) {
    // 输液/注射：优先后端已换成剂量单位的文案（4支×20 → 80毫克），禁止再收成支/瓶
    if (shouldPreferDoseUnitForInfusion(parts)) {
      const backendCore = infusionDoseCoreFromDisplay(parts.dosageDisplay);
      if (backendCore) {
        return backendCore;
      }
      if (dosePart && !isSameMedicationDoseUnit(
        parts.doseUnitCode,
        parts.doseUnitName || doseUnit,
        parts.splitDoseUnitCode,
        parts.splitDoseUnitName || splitUnit,
      )) {
        return dosePart;
      }
    }
    // 无拆零侧：仅回计量段
    if (!splitPart) {
      return dosePart;
    }
    // 单位相同或无计量侧：只回最小单位段
    if (
      !dosePart ||
      isSameMedicationDoseUnit(
        parts.doseUnitCode,
        parts.doseUnitName || doseUnit,
        parts.splitDoseUnitCode,
        parts.splitDoseUnitName || splitUnit,
      )
    ) {
      return splitPart;
    }
    return `${splitPart}(${dosePart})`;
  }

  return normalizeDoseDisplayText(parts.dosageDisplay ?? '');
}

/**
 * 输液/注射目录：列表主显一律改用计量单位。
 */
function shouldPreferDoseUnitForInfusion(parts: MedicationDoseDisplayParts): boolean {
  return parts.injectFlag === true;
}

/**
 * 输液展示核：去掉 /次；旧回包「4支(80毫克)」取括号内剂量段。
 */
function infusionDoseCoreFromDisplay(dosageDisplay?: null | string): string {
  const backend = normalizeDoseDisplayText(dosageDisplay ?? '').replace(/\/次$/u, '');
  if (!backend) {
    return '';
  }
  const parenIdx = backend.indexOf('(');
  if (parenIdx >= 0) {
    const closeIdx = backend.indexOf(')', parenIdx);
    if (closeIdx > parenIdx) {
      return trimText(backend.slice(parenIdx + 1, closeIdx));
    }
  }
  return backend;
}

/**
 * 剂量数量展示：统一阿拉伯数字（禁止一二三…）。
 * 非法/非正则原样回传。
 */
function formatFriendlyDoseQtyText(qtyText: string): string {
  const raw = trimText(qtyText);
  if (!raw) {
    return '';
  }
  const n = Number(raw);
  if (!Number.isFinite(n) || n <= 0) {
    return raw;
  }
  if (Number.isInteger(n)) {
    return String(n);
  }
  return raw;
}

/** 剂量展示单位：字典「毫升」与医嘱内容规格统一为 ml */
function normalizeDoseDisplayUnit(unitName: string): string {
  const unit = trimText(unitName);
  if (unit === '毫升') {
    return 'ml';
  }
  return unit;
}

/** 旧口径 1～10 中文数字 → 阿拉伯（兼容未重启后端的日剂量回包） */
const LEGACY_CHINESE_DOSE_QTY: Readonly<Record<string, string>> = {
  一: '1',
  二: '2',
  三: '3',
  四: '4',
  五: '5',
  六: '6',
  七: '7',
  八: '8',
  九: '9',
  十: '10',
};

/** 已拼好的剂量文案：毫升→ml，并去掉 一次/每日/首日 后的中文数字 */
function normalizeDoseDisplayText(text: string): string {
  const core = trimText(text);
  if (!core) {
    return '';
  }
  return core
    .replaceAll('毫升', 'ml')
    .replace(/(一次|每日|首日)([一二三四五六七八九十])(?=\D|$)/gu, (_m, prefix, cn) => {
      const arabic = LEGACY_CHINESE_DOSE_QTY[cn as string];
      return arabic ? `${prefix}${arabic}` : `${prefix}${cn}`;
    });
}

/** 已是列表友好成稿（含长期「一次1片，每日3片」）则不再补 /次 */
function isReadyMadeDoseSummary(text: string): boolean {
  const core = trimText(text);
  if (!core) {
    return false;
  }
  if (core.startsWith('每日') || core.startsWith('一次')) {
    return true;
  }
  return core.includes('，每日') || core.includes('，一次');
}

/** 剂量段补上「/次」（后端已带则不重复；日剂量/长期友好文案不补） */
function withPerDoseSuffix(doseCore: string): string {
  const core = trimText(doseCore);
  if (!core) {
    return '';
  }
  if (isReadyMadeDoseSummary(core)) {
    return core;
  }
  if (core.endsWith('/次')) {
    return core;
  }
  return `${core}/次`;
}

/**
 * 长期药剂量位：单次量 + 日总量（频次已在用法行展示，不再重复）。
 * 例：一次1片，每日3片（有日剂量文案时才装配；否则返回空串由调用方回落）。
 * 可选追加首日用量：…，首日12支（BR-IP-ORD-030）。
 * 数量用阿拉伯数字；「毫升」展示为 ml。
 */
export function formatLongTermMedicationDoseLine(
  options: MedicationDoseDisplayParts &
    MedicationFirstDoseDisplayParts & {
      /** 日剂量友好文案（如 每日3片） */
      dailyDoseDisplay?: null | string;
    },
): string {
  const dailyPart = normalizeDoseDisplayText(options.dailyDoseDisplay ?? '');
  if (!dailyPart) {
    // 无日剂量文案时仍可能单独展示首日用量
    return formatFirstDoseDisplay(options);
  }

  // 输液：优先按结构化计量重拼（一次250ml）；非输液优先后端 dosageDisplay
  let perDoseCore = '';
  if (options.injectFlag === true) {
    perDoseCore = formatMedicationDoseDisplay({
      dose: options.dose,
      doseUnitCode: options.doseUnitCode,
      doseUnitName: options.doseUnitName,
      splitDose: options.splitDose,
      splitDoseUnitCode: options.splitDoseUnitCode,
      splitDoseUnitName: options.splitDoseUnitName,
      injectFlag: true,
      dosageDisplay: options.dosageDisplay,
    }).replace(/\/次$/u, '');
  }
  if (!perDoseCore) {
    perDoseCore = normalizeDoseDisplayText(options.dosageDisplay ?? '').replace(/\/次$/u, '');
  }
  if (!perDoseCore) {
    perDoseCore = formatMedicationDoseDisplay({
      dose: options.dose,
      doseUnitCode: options.doseUnitCode,
      doseUnitName: options.doseUnitName,
      splitDose: options.splitDose,
      splitDoseUnitCode: options.splitDoseUnitCode,
      splitDoseUnitName: options.splitDoseUnitName,
      injectFlag: options.injectFlag,
    }).replace(/\/次$/u, '');
  }
  // 非输液：只保留最小单位段 1片(5.000毫克) → 1片
  // 输液兜底：旧回包 1瓶(250ml) → 取括号内计量段
  const parenIdx = perDoseCore.indexOf('(');
  if (parenIdx >= 0) {
    if (options.injectFlag === true) {
      const closeIdx = perDoseCore.indexOf(')', parenIdx);
      if (closeIdx > parenIdx) {
        perDoseCore = trimText(perDoseCore.slice(parenIdx + 1, closeIdx));
      }
    } else {
      perDoseCore = trimText(perDoseCore.slice(0, parenIdx));
    }
  }
  // 勿把日剂量文案再套成「一次…」
  if (perDoseCore && (perDoseCore.startsWith('每日') || perDoseCore === dailyPart)) {
    perDoseCore = '';
  }

  let perDosePart = '';
  if (perDoseCore) {
    // 分次 schedule（含逗号）：禁止套「一次」，否则变成「一次50微克,150微克」
    if (perDoseCore.includes(',') || perDoseCore.includes('，')) {
      perDosePart = perDoseCore.replace(/，/gu, ',');
    } else if (perDoseCore.startsWith('一次')) {
      perDosePart = perDoseCore;
    } else {
      const matched = perDoseCore.match(/^(\d+(?:\.\d+)?)(.*)$/u);
      if (matched) {
        const qtyText = formatFriendlyDoseQtyText(matched[1]!);
        const unitPart = normalizeDoseDisplayUnit(matched[2] ?? '');
        perDosePart = `一次${qtyText}${unitPart}`;
      } else {
        perDosePart = `一次${perDoseCore}`;
      }
    }
  }

  const baseLine = [perDosePart, dailyPart].filter((p) => p.length > 0).join('，');
  return appendFirstDoseToDoseLine(baseLine, options);
}

/**
 * 首日/首次用量展示段：有正数量时返回「首日{数量}{单位}」，否则空串。
 */
export function formatFirstDoseDisplay(options: MedicationFirstDoseDisplayParts): string {
  const raw = options.firstDose;
  if (raw === null || raw === undefined || String(raw).trim() === '') {
    return '';
  }
  const n = typeof raw === 'number' ? raw : Number(raw);
  if (!Number.isFinite(n) || n <= 0) {
    return '';
  }
  const qtyText = formatFriendlyDoseQtyText(String(n));
  const unit =
    normalizeDoseDisplayUnit(trimText(options.firstDoseUnitName)) ||
    trimText(options.firstDoseUnitCode);
  return unit ? `首日${qtyText}${unit}` : `首日${qtyText}`;
}

/**
 * 在剂量摘要后追加首日用量段（已含「首日」前缀时不重复拼接）。
 */
export function appendFirstDoseToDoseLine(
  baseLine: string,
  options: MedicationFirstDoseDisplayParts,
): string {
  const firstPart = formatFirstDoseDisplay(options);
  if (!firstPart) {
    return trimText(baseLine);
  }
  const base = trimText(baseLine);
  if (!base) {
    return firstPart;
  }
  // 已拼过首日段则保持原样，避免成组/二次格式化重复
  if (base.includes('首日')) {
    return base;
  }
  return `${base}，${firstPart}`;
}

/**
 * 列表剂量摘要行：单次剂量主文案+/次 + 可选「共总量」；末尾句号与历史口径一致。
 * 已是长期友好文案（一次…，每日…）时原样返回，不再补 /次。
 * 有首日用量时追加「，首日…」。
 */
export function formatMedicationDoseSummaryLine(options: MedicationDoseSummaryOptions): string {
  const readyDaily = normalizeDoseDisplayText(options.dosageDisplay ?? '');
  // 长期友好成稿或旧「每日3片」：不再拼 /次 / 共
  if (isReadyMadeDoseSummary(readyDaily)) {
    return appendFirstDoseToDoseLine(readyDaily, options);
  }
  const left = withPerDoseSuffix(formatMedicationDoseDisplay(options));
  const includeTotal = options.includeTotal !== false;
  let right = '';
  if (includeTotal) {
    const qty = trimText(options.quantity);
    if (qty) {
      const unit = options.resolveTotalUnitLabel
        ? trimText(options.resolveTotalUnitLabel(options.unitName, options.unitCode))
        : trimText(options.unitName) || trimText(options.unitCode);
      right = unit ? `共${qty}${unit}` : `共${qty}`;
    }
  }
  let base = '';
  if (left && right) {
    base = `${left}，${right}。`;
  } else if (left) {
    base = `${left}。`;
  } else if (right) {
    base = `${right}。`;
  }
  return appendFirstDoseToDoseLine(base, options);
}

/**
 * 编辑卡收起态：本地双单位 → 最小单位为主、括号内为计量（含 /次）。
 */
export function formatWesternEditDoseSegment(item: {
  doseConvertRatio?: null | number;
  doseMainUnit?: null | string;
  doseSubUnit?: null | string;
  singleDose?: null | number;
}): string {
  const doseUnit = trimText(item.doseSubUnit);
  const splitUnit = trimText(item.doseMainUnit);
  const hasSplit = parsePositiveQty(item.singleDose) !== undefined;
  const hasDose = parsePositiveQty(item.doseConvertRatio) !== undefined;

  if (hasSplit || hasDose) {
    return withPerDoseSuffix(
      formatMedicationDoseDisplay({
        dose: item.doseConvertRatio,
        doseUnitName: doseUnit || undefined,
        splitDose: item.singleDose,
        splitDoseUnitName: splitUnit || undefined,
      }),
    );
  }
  return '—';
}
