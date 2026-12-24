/**
 * 本诊开立总览：西药/输液按自动分方后的处方号聚卡；申请单按 AR 单号；
 * 单开耗材与无 AR 的检查/检验/治疗单独成组；中药按方。
 */
import type { DoctorStationAdviceRowDto } from '#/api/doctor-station/advice.types';
import type { ElepEncounterPrescriptionItemDto } from '#/api/doctor-station/elep.types';
import type { TcmRxHeaderDto } from '#/api/doctor-station/tcm.types';

import { httpListDoctorStationAdvice } from '#/api/doctor-station/advice.http';
import { httpListElepEncounterPrescriptions } from '#/api/doctor-station/elep.http';
import { httpListTcmHerbalPrescriptions } from '#/api/doctor-station/tcm.http';
import { resolveElepStatusLabel } from '#/components/doctor-station/elep-advice/services/elep-status.service';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { formatMoneyYuanWithSymbol } from '#/utils/format/money-scale';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { isElepUiEnabled } from '#/utils/project-optional-modules';
import { isServiceApplyFormPrescriptionNo } from '#/utils/service-apply-form-group-display';

import { isLabOrExamCatalogCode } from '#/components/doctor-station/report-query/open-lis-pacs-report';

import { inferAdviceRowResourceType } from '../advice/services/advice-list';

import { OVERVIEW_DRILL_TABS, type OverviewDrillTab } from './order-panel-tabs';

export type OrderOverviewKind =
  | 'apply'
  | 'device'
  | 'elep'
  | 'infusion'
  | 'service'
  | 'tcm'
  | 'western';

/** 单据内单行摘要（卡片/列表明细） */
export interface OrderOverviewLineItem {
  key: string;
  name: string;
  /** 规格 / 部位等 */
  specText?: string;
  /** 单次剂量，如 2毫克/次 */
  dosageText?: string;
  /** 频次，如 每日两次 */
  rateText?: string;
  /** 用法，如 静脉滴注 */
  methodText?: string;
  /** 天数，如 2天 */
  daysText?: string;
  /** 行金额展示 */
  amountText?: string;
}

export interface OrderOverviewRow {
  key: string;
  kind: OrderOverviewKind;
  kindLabel: string;
  /**
   * 兼容旧「名称」列：短标题 + 明细名拼接（列表窄列仍可用）。
   * 新布局优先用 title + lines。
   */
  name: string;
  /** 单据短标题：类型语义名，不展示处方号/申请单号 */
  title: string;
  statusText: string;
  statusCode: string;
  /** 费用状态文案（已收费/未收费等） */
  chargeText: string;
  timeText: string;
  /** 点击下钻目标顶栏 Tab */
  drillTab: OverviewDrillTab;
  draft: boolean;
  /** 处方号 / 申请单号（内部定位报告用，列表不展示） */
  prescriptionNo?: string;
  /** 申请单号（kind=apply，同 prescriptionNo） */
  applyFormNo?: string;
  /** 是否药嘱成组（groupId） */
  medicationGrouped?: boolean;
  /** 服务申请 ID（单开检查/检验定位报告） */
  serviceRequestId?: string;
  /** 目录类目 code（检验/检查判定用） */
  catalogCategoryCode?: string;
  /** 是否可查看 LIS/PACS 报告 */
  canViewReport?: boolean;
  /** 单据内明细行数 */
  lineCount?: number;
  /** 结构化明细 */
  lines: OrderOverviewLineItem[];
  /** 开立医生 */
  doctorName?: string;
  /** 诊断摘要 */
  diagnosisText?: string;
  /** 费用性质（自费/医保等） */
  feeNatureText?: string;
  /** 单据金额合计（有值才展示） */
  amountText?: string;
  /** 中药：剂数 / 用法 / 天数等方头摘要 */
  headerSummary?: string;
}

export interface OrderOverviewResult {
  rows: OrderOverviewRow[];
  draftCount: number;
  /** 西药明细行数（摘要用，非处方张数） */
  westernCount: number;
  /** 输液明细行数 */
  infusionCount: number;
  applyCount: number;
  /** 单开耗材明细行数 */
  deviceCount: number;
  /** 单开检查/检验/治疗（非 AR 申请单）明细行数 */
  serviceCount: number;
  tcmCount: number;
  elepCount: number;
}

function kindLabel(kind: OrderOverviewKind): string {
  if (kind === 'western') return '西药';
  if (kind === 'infusion') return '输液';
  if (kind === 'apply') return '申请单';
  if (kind === 'device') return '耗材';
  if (kind === 'service') return '诊疗';
  if (kind === 'tcm') return '中药饮片';
  return '电子处方';
}

/** 单开诊疗行展示标签：优先目录分类名（检查/检验/治疗） */
function standaloneServiceKindLabel(dto: DoctorStationAdviceRowDto): string {
  const cat = String(dto.catalogCategoryName ?? '').trim();
  if (cat) return cat;
  const code = String(dto.serviceCategoryEnum ?? dto.catalogCategoryCode ?? '')
    .trim()
    .toUpperCase();
  if (code.includes('EXAM') || code === '11' || code === 'CHECK') return '检查';
  if (code.includes('LAB') || code === '12' || code === 'TEST') return '检验';
  if (code.includes('TREAT') || code === '13') return '治疗';
  return '诊疗';
}

function isDraftCode(code?: null | string): boolean {
  return (
    String(code ?? '')
      .trim()
      .toUpperCase() === 'DRAFT'
  );
}

function adviceName(dto: DoctorStationAdviceRowDto): string {
  return (
    String(dto.adviceDisplayName ?? '').trim() ||
    String(dto.contentSummary ?? '').trim() ||
    '—'
  );
}

/** ISO / 后端时间 → 本地可读（去掉 T/Z 毫秒） */
export function formatOverviewTime(raw?: null | string): string {
  const text = String(raw ?? '').trim();
  if (!text) return '';
  const normalized = text.includes('T') ? text : text.replace(' ', 'T');
  const d = new Date(normalized);
  if (Number.isNaN(d.getTime())) {
    return text.replace('T', ' ').replace(/\.\d+Z?$/, '').replace(/Z$/, '');
  }
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

function formatAmount(raw?: null | number | string): string {
  if (raw === null || raw === undefined || String(raw).trim() === '') return '';
  const n = Number(raw);
  if (!Number.isFinite(n)) return '';
  return formatMoneyYuanWithSymbol(n);
}

/** 用药天数展示：正数才拼「N天」 */
function adviceDaysText(dto: DoctorStationAdviceRowDto): string | undefined {
  const daysRaw = dto.dispensePerDuration;
  if (daysRaw === null || daysRaw === undefined || String(daysRaw).trim() === '') {
    return undefined;
  }
  const days = Number(daysRaw);
  if (!Number.isFinite(days) || days <= 0) {
    return undefined;
  }
  return `${days}天`;
}

function adviceSpecText(dto: DoctorStationAdviceRowDto): string {
  const spec = String(dto.specificationText ?? '').trim();
  const pack = String(dto.packageSplitRatioText ?? '').trim();
  if (spec && pack && !spec.includes(pack)) return `${spec}${pack}`;
  return spec || pack;
}

function toAdviceLine(dto: DoctorStationAdviceRowDto, index: number): OrderOverviewLineItem {
  const id =
    preserveApiIdForRequest(dto.requestId) ||
    preserveApiIdForRequest(dto.listRowKey) ||
    `line-${index}`;
  return {
    key: id,
    name: adviceName(dto),
    specText: adviceSpecText(dto) || undefined,
    dosageText: String(dto.dosageDisplay ?? '').trim() || undefined,
    rateText: String(dto.rateName ?? '').trim() || undefined,
    methodText: String(dto.methodName ?? '').trim() || undefined,
    daysText: adviceDaysText(dto),
    amountText:
      formatAmount(dto.lineDisplayTotalPrice ?? dto.lineTotalAmount) || undefined,
  };
}

function sumAmountText(
  amounts: Array<null | number | string | undefined>,
): string | undefined {
  let sum = 0;
  let hit = 0;
  for (const raw of amounts) {
    if (raw === null || raw === undefined || String(raw).trim() === '') continue;
    const n = Number(raw);
    if (!Number.isFinite(n)) continue;
    sum += n;
    hit += 1;
  }
  if (hit === 0) return undefined;
  return formatMoneyYuanWithSymbol(sum);
}

function pickFirstText(values: Array<null | string | undefined>): string | undefined {
  for (const v of values) {
    const t = String(v ?? '').trim();
    if (t) return t;
  }
  return undefined;
}

type MedGroupBucket = {
  lines: OrderOverviewLineItem[];
  amountParts: Array<number | string>;
  infusionLineCount: number;
  westernLineCount: number;
  statusCode: string;
  statusText: string;
  chargeText: string;
  timeText: string;
  draft: boolean;
  doctorName?: string;
  diagnosisText?: string;
  feeNatureText?: string;
  prescriptionNo?: string;
  medicationGrouped: boolean;
};

/**
 * 药嘱聚合键：有 groupId 按成组；否则同非 AR 处方号聚一方；再否则单行。
 */
function resolveMedicationOverviewGroupKey(dto: DoctorStationAdviceRowDto): string {
  const gid = String(dto.groupId ?? '').trim();
  if (gid) {
    return `grp:${gid}`;
  }
  const rxNo = String(dto.prescriptionNo ?? '').trim();
  if (rxNo && !isServiceApplyFormPrescriptionNo(rxNo)) {
    return `rx:${rxNo}`;
  }
  const reqId = preserveApiIdForRequest(dto.requestId);
  if (reqId) {
    return `req:${reqId}`;
  }
  return `orphan:${Math.random()}`;
}

/**
 * 西药/输液：成组按 groupId；同处方未成组按处方号；申请单行跳过。
 */
function mapMedicationPrescriptionGroups(
  adviceList: DoctorStationAdviceRowDto[],
): { rows: OrderOverviewRow[]; westernLineCount: number; infusionLineCount: number } {
  const groups = new Map<string, MedGroupBucket>();
  let westernLineCount = 0;
  let infusionLineCount = 0;
  let lineSeq = 0;

  for (const dto of adviceList) {
    if (isServiceApplyFormPrescriptionNo(dto.prescriptionNo)) {
      continue;
    }
    const rt = String(dto.resourceType ?? '')
      .trim()
      .toUpperCase();
    const isMed =
      rt === 'MEDICATION' ||
      rt === 'MED' ||
      String(dto.productTableName ?? '')
        .toLowerCase()
        .includes('medication');
    if (!isMed) {
      continue;
    }

    const infusion = dto.injectionFlag === true;
    if (infusion) {
      infusionLineCount += 1;
    } else {
      westernLineCount += 1;
    }

    const rxNo = String(dto.prescriptionNo ?? '').trim();
    const statusCode = String(dto.statusEnum ?? '').trim();
    const draft = isDraftCode(statusCode);
    const groupKey = resolveMedicationOverviewGroupKey(dto);
    const medicationGrouped = groupKey.startsWith('grp:');

    const line = toAdviceLine(dto, lineSeq++);
    const amountPart = dto.lineDisplayTotalPrice ?? dto.lineTotalAmount;
    const doctorName = String(dto.authoredByName ?? '').trim() || undefined;
    const diagnosisText =
      String(dto.diagnosisSummary ?? '').trim() ||
      String(dto.conditionDefinitionName ?? '').trim() ||
      String(dto.boundConditionName ?? '').trim() ||
      undefined;
    const feeNatureText = String(dto.feeNatureText ?? '').trim() || undefined;
    const timeText = formatOverviewTime(dto.reqAuthoredTime || dto.reqOpenedTime);

    const existing = groups.get(groupKey);
    if (!existing) {
      groups.set(groupKey, {
        lines: line.name && line.name !== '—' ? [line] : [],
        amountParts:
          amountPart !== null && amountPart !== undefined && String(amountPart).trim() !== ''
            ? [amountPart]
            : [],
        infusionLineCount: infusion ? 1 : 0,
        westernLineCount: infusion ? 0 : 1,
        statusCode,
        statusText: String(dto.statusEnumText ?? '').trim() || statusCode || '—',
        chargeText:
          String(dto.chargeStatusEnumText ?? '').trim() ||
          String(dto.chargeStatusEnum ?? '').trim() ||
          '—',
        timeText,
        draft,
        doctorName,
        diagnosisText,
        feeNatureText,
        prescriptionNo: rxNo || undefined,
        medicationGrouped,
      });
      continue;
    }
    if (line.name && line.name !== '—') {
      existing.lines.push(line);
    }
    if (amountPart !== null && amountPart !== undefined && String(amountPart).trim() !== '') {
      existing.amountParts.push(amountPart);
    }
    if (infusion) {
      existing.infusionLineCount += 1;
    } else {
      existing.westernLineCount += 1;
    }
    if (!existing.doctorName && doctorName) existing.doctorName = doctorName;
    if (!existing.diagnosisText && diagnosisText) existing.diagnosisText = diagnosisText;
    if (!existing.feeNatureText && feeNatureText) existing.feeNatureText = feeNatureText;
    if (!existing.timeText && timeText) existing.timeText = timeText;
    if (!existing.prescriptionNo && rxNo) existing.prescriptionNo = rxNo;
    if (draft) {
      existing.draft = true;
      existing.statusCode = statusCode;
      existing.statusText = String(dto.statusEnumText ?? '').trim() || statusCode || '—';
    }
  }

  const rows: OrderOverviewRow[] = [];
  for (const [groupKey, g] of groups) {
    const infusionDominant = g.infusionLineCount > 0 && g.westernLineCount === 0;
    const kind: OrderOverviewKind = infusionDominant ? 'infusion' : 'western';
    const baseTitle = kindLabel(kind);
    const title = g.draft ? `待签发${baseTitle}` : baseTitle;
    const namePreview = g.lines.map((l) => l.name).filter(Boolean);
    const name =
      namePreview.length > 0 ? `${title}：${namePreview.join('、')}` : title;
    rows.push({
      key: `med-${groupKey}`,
      kind,
      kindLabel: kindLabel(kind),
      name,
      title,
      statusText: g.statusText,
      statusCode: g.statusCode,
      chargeText: g.chargeText,
      timeText: g.timeText,
      drillTab: OVERVIEW_DRILL_TABS.ORDER,
      draft: g.draft,
      prescriptionNo: g.prescriptionNo,
      // 仅同组号且 ≥2 条才标成组；单条药嘱也会带 groupId，不能当「组」
      medicationGrouped:
        groupKey.startsWith('grp:') && g.westernLineCount + g.infusionLineCount > 1,
      lineCount: g.lines.length,
      lines: g.lines,
      doctorName: g.doctorName,
      diagnosisText: g.diagnosisText,
      feeNatureText: g.feeNatureText,
      amountText: sumAmountText(g.amountParts),
    });
  }
  return { rows, westernLineCount, infusionLineCount };
}

/** 申请单按 prescriptionNo（AR）聚合成一行 */
function mapApplyGroups(adviceList: DoctorStationAdviceRowDto[]): OrderOverviewRow[] {
  const groups = new Map<
    string,
    {
      lines: OrderOverviewLineItem[];
      amountParts: Array<number | string>;
      statusCode: string;
      statusText: string;
      chargeText: string;
      timeText: string;
      draft: boolean;
      doctorName?: string;
      diagnosisText?: string;
      feeNatureText?: string;
      canViewReport: boolean;
    }
  >();
  let lineSeq = 0;
  for (const dto of adviceList) {
    if (!isServiceApplyFormPrescriptionNo(dto.prescriptionNo)) {
      continue;
    }
    const formNo = String(dto.prescriptionNo ?? '').trim();
    if (!formNo) continue;
    const line = toAdviceLine(dto, lineSeq++);
    const amountPart = dto.lineDisplayTotalPrice ?? dto.lineTotalAmount;
    const statusCode = String(dto.statusEnum ?? '').trim();
    const doctorName = String(dto.authoredByName ?? '').trim() || undefined;
    const diagnosisText =
      String(dto.diagnosisSummary ?? '').trim() ||
      String(dto.conditionDefinitionName ?? '').trim() ||
      undefined;
    const feeNatureText = String(dto.feeNatureText ?? '').trim() || undefined;
    const timeText = formatOverviewTime(dto.reqAuthoredTime || dto.reqOpenedTime);
    const rowCanViewReport = isLabOrExamCatalogCode(
      dto.catalogCategoryCode ?? dto.serviceCategoryEnum,
    );
    const existing = groups.get(formNo);
    if (!existing) {
      groups.set(formNo, {
        lines: line.name && line.name !== '—' ? [line] : [],
        amountParts:
          amountPart !== null && amountPart !== undefined && String(amountPart).trim() !== ''
            ? [amountPart]
            : [],
        statusCode,
        statusText: String(dto.statusEnumText ?? '').trim() || statusCode || '—',
        chargeText:
          String(dto.chargeStatusEnumText ?? '').trim() ||
          String(dto.chargeStatusEnum ?? '').trim() ||
          '—',
        timeText,
        draft: isDraftCode(statusCode),
        doctorName,
        diagnosisText,
        feeNatureText,
        canViewReport: rowCanViewReport,
      });
      continue;
    }
    if (rowCanViewReport) {
      existing.canViewReport = true;
    }
    if (line.name && line.name !== '—') {
      existing.lines.push(line);
    }
    if (amountPart !== null && amountPart !== undefined && String(amountPart).trim() !== '') {
      existing.amountParts.push(amountPart);
    }
    if (!existing.doctorName && doctorName) existing.doctorName = doctorName;
    if (!existing.diagnosisText && diagnosisText) existing.diagnosisText = diagnosisText;
    if (!existing.feeNatureText && feeNatureText) existing.feeNatureText = feeNatureText;
    if (!existing.timeText && timeText) existing.timeText = timeText;
    if (isDraftCode(statusCode)) {
      existing.draft = true;
      existing.statusCode = statusCode;
      existing.statusText = String(dto.statusEnumText ?? '').trim() || statusCode || '—';
    }
  }
  const rows: OrderOverviewRow[] = [];
  for (const [formNo, g] of groups) {
    const title = g.draft ? '待签发申请单' : '申请单';
    const namePreview = g.lines.map((l) => l.name).filter(Boolean);
    rows.push({
      key: `apply-${formNo}`,
      kind: 'apply',
      kindLabel: kindLabel('apply'),
      name: namePreview.length > 0 ? `${title}：${namePreview.join('、')}` : title,
      title,
      statusText: g.statusText,
      statusCode: g.statusCode,
      chargeText: g.chargeText,
      timeText: g.timeText,
      drillTab: OVERVIEW_DRILL_TABS.ORDER,
      draft: g.draft,
      prescriptionNo: formNo,
      applyFormNo: formNo,
      canViewReport: g.canViewReport,
      lineCount: g.lines.length,
      lines: g.lines,
      doctorName: g.doctorName,
      diagnosisText: g.diagnosisText,
      feeNatureText: g.feeNatureText,
      amountText: sumAmountText(g.amountParts),
    });
  }
  return rows;
}

type StandaloneGroupBucket = {
  lines: OrderOverviewLineItem[];
  amountParts: Array<number | string>;
  statusCode: string;
  statusText: string;
  chargeText: string;
  timeText: string;
  draft: boolean;
  doctorName?: string;
  diagnosisText?: string;
  feeNatureText?: string;
  kindLabel: string;
  serviceRequestId?: string;
  catalogCategoryCode?: string;
  canViewReport: boolean;
};

/**
 * 单开耗材 / 无 AR 号的检查·检验·治疗：
 * 医嘱表里直接开立、不进申请单聚组的行，此前被西药/AR 两条映射丢弃。
 */
function mapDeviceAndStandaloneServiceGroups(adviceList: DoctorStationAdviceRowDto[]): {
  rows: OrderOverviewRow[];
  deviceCount: number;
  serviceCount: number;
} {
  const groups = new Map<string, StandaloneGroupBucket>();
  let deviceCount = 0;
  let serviceCount = 0;
  let lineSeq = 0;

  for (const dto of adviceList) {
    if (isServiceApplyFormPrescriptionNo(dto.prescriptionNo)) {
      continue;
    }
    const rt = inferAdviceRowResourceType(dto);
    if (rt !== 'DEVICE' && rt !== 'SERVICE') {
      continue;
    }
    if (rt === 'DEVICE') {
      deviceCount += 1;
    } else {
      serviceCount += 1;
    }

    const rxNo = String(dto.prescriptionNo ?? '').trim();
    const statusCode = String(dto.statusEnum ?? '').trim();
    const draft = isDraftCode(statusCode);
    const kindKey = rt === 'DEVICE' ? 'device' : 'service';
    const groupKey = rxNo
      ? `${kindKey}:rx:${rxNo}`
      : draft
        ? `${kindKey}:draft`
        : `${kindKey}:orphan:${preserveApiIdForRequest(dto.requestId) ?? lineSeq}`;

    const line = toAdviceLine(dto, lineSeq++);
    const amountPart = dto.lineDisplayTotalPrice ?? dto.lineTotalAmount;
    const doctorName = String(dto.authoredByName ?? '').trim() || undefined;
    const diagnosisText =
      String(dto.diagnosisSummary ?? '').trim() ||
      String(dto.conditionDefinitionName ?? '').trim() ||
      undefined;
    const feeNatureText = String(dto.feeNatureText ?? '').trim() || undefined;
    const timeText = formatOverviewTime(dto.reqAuthoredTime || dto.reqOpenedTime);
    const rowKindLabel =
      rt === 'DEVICE' ? kindLabel('device') : standaloneServiceKindLabel(dto);
    const catalogCategoryCode = String(
      dto.catalogCategoryCode ?? dto.serviceCategoryEnum ?? '',
    ).trim();
    const serviceRequestId = preserveApiIdForRequest(dto.requestId) || undefined;
    const canViewReport =
      rt === 'SERVICE' && isLabOrExamCatalogCode(catalogCategoryCode);

    const existing = groups.get(groupKey);
    if (!existing) {
      groups.set(groupKey, {
        lines: line.name && line.name !== '—' ? [line] : [],
        amountParts:
          amountPart !== null && amountPart !== undefined && String(amountPart).trim() !== ''
            ? [amountPart]
            : [],
        statusCode,
        statusText: String(dto.statusEnumText ?? '').trim() || statusCode || '—',
        chargeText:
          String(dto.chargeStatusEnumText ?? '').trim() ||
          String(dto.chargeStatusEnum ?? '').trim() ||
          '—',
        timeText,
        draft,
        doctorName,
        diagnosisText,
        feeNatureText,
        kindLabel: rowKindLabel,
        serviceRequestId,
        catalogCategoryCode: catalogCategoryCode || undefined,
        canViewReport,
      });
      continue;
    }
    if (canViewReport) {
      existing.canViewReport = true;
    }
    if (!existing.serviceRequestId && serviceRequestId) {
      existing.serviceRequestId = serviceRequestId;
    }
    if (!existing.catalogCategoryCode && catalogCategoryCode) {
      existing.catalogCategoryCode = catalogCategoryCode;
    }
    if (line.name && line.name !== '—') {
      existing.lines.push(line);
    }
    if (amountPart !== null && amountPart !== undefined && String(amountPart).trim() !== '') {
      existing.amountParts.push(amountPart);
    }
    if (!existing.doctorName && doctorName) existing.doctorName = doctorName;
    if (!existing.diagnosisText && diagnosisText) existing.diagnosisText = diagnosisText;
    if (!existing.feeNatureText && feeNatureText) existing.feeNatureText = feeNatureText;
    if (!existing.timeText && timeText) existing.timeText = timeText;
    if (draft) {
      existing.draft = true;
      existing.statusCode = statusCode;
      existing.statusText = String(dto.statusEnumText ?? '').trim() || statusCode || '—';
    }
  }

  const rows: OrderOverviewRow[] = [];
  for (const [groupKey, g] of groups) {
    const isDevice = groupKey.startsWith('device:');
    const kind: OrderOverviewKind = isDevice ? 'device' : 'service';
    const rxNo = groupKey.includes(':rx:') ? groupKey.split(':rx:')[1] ?? '' : '';
    const isDraftBucket = groupKey.endsWith(':draft');
    const title = isDraftBucket ? `待签发${g.kindLabel}` : g.kindLabel;
    const namePreview = g.lines.map((l) => l.name).filter(Boolean);
    rows.push({
      key: `misc-${groupKey}`,
      kind,
      kindLabel: g.kindLabel,
      name: namePreview.length > 0 ? `${title}：${namePreview.join('、')}` : title,
      title,
      statusText: g.statusText,
      statusCode: g.statusCode,
      chargeText: g.chargeText,
      timeText: g.timeText,
      drillTab: OVERVIEW_DRILL_TABS.ORDER,
      draft: g.draft || isDraftBucket,
      prescriptionNo: rxNo || undefined,
      serviceRequestId: g.serviceRequestId,
      catalogCategoryCode: g.catalogCategoryCode,
      canViewReport: g.canViewReport,
      lineCount: g.lines.length,
      lines: g.lines,
      doctorName: g.doctorName,
      diagnosisText: g.diagnosisText,
      feeNatureText: g.feeNatureText,
      amountText: sumAmountText(g.amountParts),
    });
  }
  return { rows, deviceCount, serviceCount };
}

function mapTcm(header: TcmRxHeaderDto, index: number): OrderOverviewRow {
  const key =
    preserveApiIdForRequest(header.prescriptionGroupKey) ||
    preserveApiIdForRequest(header.prescriptionNo) ||
    `tcm-${index}`;
  const lines: OrderOverviewLineItem[] = (header.lines ?? []).map((line, i) => {
    const dose = String(line.dose ?? '').trim();
    const unit = String(line.doseUnitName ?? '').trim();
    const dosageText = dose ? `${dose}${unit}` : undefined;
    return {
      key: preserveApiIdForRequest(line.medicationRequestId) || `tcm-line-${i}`,
      name: String(line.medicationName ?? '').trim() || '—',
      dosageText,
      amountText: formatAmount(line.retailUnitPrice) || undefined,
    };
  });
  const rxNo = String(header.prescriptionNo ?? '').trim();
  const statusCode = String(header.statusEnum ?? header.displayStatusEnum ?? '').trim();
  const title = isDraftCode(statusCode) ? '待签发中药饮片' : '中药饮片';
  const namePreview = lines
    .map((l) => {
      const n = String(l.name ?? '').trim();
      if (!n || n === '—') return '';
      const dose = String(l.dosageText ?? '').trim();
      return dose ? `${n} ${dose}` : n;
    })
    .filter(Boolean);
  const doseQty = String(header.chineseHerbsDoseQuantity ?? '').trim();
  const method = String(header.methodName ?? '').trim();
  const rate = String(header.rateName ?? '').trim();
  const days = header.days != null && Number(header.days) > 0 ? `${header.days}天` : '';
  const headerSummary = [doseQty ? `${doseQty}剂` : '', method, rate, days]
    .filter(Boolean)
    .join(' · ');
  return {
    key: `tcm-${key}`,
    kind: 'tcm',
    kindLabel: kindLabel('tcm'),
    // 兼容旧「名称」列：展示全部药材+剂量，不再截断前几味
    name: namePreview.length > 0 ? namePreview.join('、') : title,
    title,
    statusText:
      String(header.displayStatusEnumText ?? '').trim() || statusCode || '—',
    statusCode,
    chargeText:
      String(header.chargeStatusText ?? '').trim() ||
      String(header.chargeStatusEnum ?? '').trim() ||
      '—',
    timeText: '',
    drillTab: OVERVIEW_DRILL_TABS.TCM,
    draft: isDraftCode(statusCode),
    prescriptionNo: rxNo || undefined,
    lineCount: lines.length,
    lines,
    headerSummary: headerSummary || undefined,
    feeNatureText: String(header.feeNatureText ?? '').trim() || undefined,
    amountText: sumAmountText((header.lines ?? []).map((l) => l.retailUnitPrice)),
  };
}

function mapElep(item: ElepEncounterPrescriptionItemDto, index: number): OrderOverviewRow {
  const id = preserveApiIdForRequest(item.prescriptionId) || `elep-${index}`;
  const statusCode = String(item.localStatus ?? '').trim();
  const rxNo = String(item.hospRxno ?? item.prescriptionNo ?? '').trim();
  const title = isDraftCode(statusCode) ? '待签发电子处方' : '电子处方';
  const drugSummary = String(item.drugSummary ?? '').trim();
  const lines: OrderOverviewLineItem[] = drugSummary
    ? drugSummary.split(/[、,，]/).map((name, i) => ({
        key: `${id}-d-${i}`,
        name: name.trim(),
      })).filter((l) => l.name)
    : [];
  return {
    key: `elep-${id}`,
    kind: 'elep',
    kindLabel: kindLabel('elep'),
    name: drugSummary || title,
    title,
    statusText: resolveElepStatusLabel(statusCode) || statusCode || '—',
    statusCode,
    chargeText: '—',
    timeText: formatOverviewTime(item.prscTime),
    drillTab: OVERVIEW_DRILL_TABS.PRESCRIPTION,
    draft: isDraftCode(statusCode),
    prescriptionNo: rxNo || undefined,
    lineCount: lines.length || undefined,
    lines,
    doctorName: pickFirstText([item.prscDrName]),
    diagnosisText: pickFirstText([item.mainDiagName]),
  };
}

/** 拉取本诊开立总览行（处方/申请单按分方·单号聚合） */
export async function fetchOrderOverview(params: {
  encounterId: string;
  patientId: string;
}): Promise<OrderOverviewResult> {
  const encounterId = preserveApiIdForRequest(params.encounterId) ?? '';
  const patientId = preserveApiIdForRequest(params.patientId) ?? '';
  if (!encounterId || !patientId) {
    return {
      rows: [],
      draftCount: 0,
      westernCount: 0,
      infusionCount: 0,
      applyCount: 0,
      deviceCount: 0,
      serviceCount: 0,
      tcmCount: 0,
      elepCount: 0,
    };
  }

  const includeElep = isElepUiEnabled();
  const [adviceRes, tcmRes, elepItems] = await Promise.all([
    httpListDoctorStationAdvice({ encounterId, patientId, onlyMine: false }).catch(() => null),
    httpListTcmHerbalPrescriptions({ encounterId, patientId }).catch(() => null),
    includeElep
      ? httpListElepEncounterPrescriptions({ encounterId }).catch(
          () => [] as ElepEncounterPrescriptionItemDto[],
        )
      : Promise.resolve([] as ElepEncounterPrescriptionItemDto[]),
  ]);

  const adviceList = parsePagedRowsFromApiData<DoctorStationAdviceRowDto>(adviceRes).content;
  const med = mapMedicationPrescriptionGroups(adviceList);
  const applyRows = mapApplyGroups(adviceList);
  const misc = mapDeviceAndStandaloneServiceGroups(adviceList);
  const tcmRows = (tcmRes?.prescriptions ?? []).map((h, i) => mapTcm(h, i));
  const elepRows = (elepItems ?? []).map((item, i) => mapElep(item, i));

  const rows = [...med.rows, ...applyRows, ...misc.rows, ...tcmRows, ...elepRows];
  return {
    rows,
    draftCount: rows.filter((r) => r.draft).length,
    westernCount: med.westernLineCount,
    infusionCount: med.infusionLineCount,
    applyCount: applyRows.length,
    deviceCount: misc.deviceCount,
    serviceCount: misc.serviceCount,
    tcmCount: tcmRows.length,
    elepCount: elepRows.length,
  };
}
