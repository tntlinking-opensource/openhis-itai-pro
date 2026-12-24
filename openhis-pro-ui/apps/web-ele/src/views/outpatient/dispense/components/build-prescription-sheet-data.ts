import { formatInventoryLotRemainingText } from '../services/dispense-lot-pick';

import type {
  PrescriptionSheetData,
  PrescriptionSheetLine,
  PrescriptionSheetStockLine,
} from './prescription-sheet.types';
import type {
  DispensePrescriptionBlock,
  DispensePrescriptionLine,
  DispenseQueuePatient,
} from './types';

import type { TcmHerbGridDisplayRow } from '#/utils/tcm-prescription-display';
import { formatMoneyYuan, sumMoneyThenSettle } from '#/utils/format/money-scale';
import { unionDiagnosisDisplayNamesOrDash } from '#/utils/diagnosis/union-diagnosis-display-names';

export interface BuildPrescriptionSheetDataOptions {
  hospitalName?: string;
  feeNatureLabel?: string;
  /**
   * 调配人展示名兜底（优先用处方块 preparerPractitionerName）。
   * 对应后端 preparerPractitionerName。
   */
  preparerName?: string;
  /**
   * 发药人展示名兜底（优先用处方块 dispensingPractitionerName）。
   * 对应后端 dispensingPractitionerName。
   */
  dispenserName?: string;
  /**
   * 划价人展示名兜底（优先用处方块 pricingPractitionerName）。
   * 对应后端 pricingPractitionerName。
   */
  pricingClerkName?: string;
  /** 中药处方：中医主诊断（病证合并） */
  tcmDiagnosisText?: string;
  /**
   * 页眉副标题覆盖（医生站传「处方单/中药处方单」；发药工作站默认「发药单/中药发药单」）。
   */
  documentTitle?: string;
  /** 扫码回填的追溯码（优先于行上原值） */
  traceCodeByLineId?: Record<string, string>;
}

/** 从开立时间等字段截取 YYYY-MM-DD（兼容接口把时间当 number） */
function toDatePart(isoLike: null | number | string | undefined): string {
  const t = String(isoLike ?? '').trim();
  if (t.length >= 10) return t.slice(0, 10);
  return t;
}

/** 明细金额累加：非数字占位（如「—」）不计入，避免 Decimal 抛错 */
function amountToSumNumber(raw: null | number | string | undefined): number {
  const s = String(raw ?? '')
    .trim()
    .replaceAll(',', '');
  if (!s) return 0;
  const n = Number(s);
  return Number.isFinite(n) ? n : 0;
}

/** 处方块状态 → 笺面展示文案（与列表明细 Tag 一致） */
function blockStatusToLabel(status: DispensePrescriptionBlock['status']): string {
  if (status === 'blocking') return '拦截';
  if (status === 'partial') return '部分可发';
  if (status === 'prepared') return '已配药';
  if (status === 'completed') return '已发';
  return '待发';
}

/** 空值统一为「—」，与笺面其他字段兜底一致（兼容接口 number，禁直接 .trim） */
function displayOrDash(raw: null | number | string | undefined): string {
  const t = String(raw ?? '').trim();
  return t || '—';
}

/** 主键/货位 id 统一成非空字符串；非法空串回 undefined */
function toOptionalIdString(raw: null | number | string | undefined): string | undefined {
  const t = String(raw ?? '').trim();
  return t || undefined;
}

/** 货位展示名：有真实名才回；禁「库房级」占位 */
function sanitizeStoreDisplayName(raw: null | number | string | undefined): string | undefined {
  const t = String(raw ?? '').trim();
  if (!t || t === '—' || t === '-' || t === '库房级') return undefined;
  return t;
}

/** 仅待发可改批号（已配药一键重试不会再走 savePrepare） */
function blockAllowsLotChange(status: DispensePrescriptionBlock['status']): boolean {
  return status === 'pending';
}

/**
 * 明细行 → 笺面批号可改能力（本库有候选 + 处方可发）。
 *
 * @param line 处方明细
 * @param blockCanChange 方头状态是否允许
 */
function resolveLineLotPick(
  line: DispensePrescriptionLine,
  blockCanChange: boolean,
): {
  canChangeLot: boolean;
  lotPickOptions?: DispensePrescriptionLine['inventoryPickOptions'];
  locationStorePickEnabled?: boolean;
  locationStoreOptions?: DispensePrescriptionLine['locationStoreOptions'];
  inventoryCandidates?: DispensePrescriptionLine['inventoryCandidates'];
  dispenseLocationId?: string;
  unitCode?: string;
  unitText?: string;
  packageUnitCode?: string;
  packageUnitRatio?: number;
  packageSplitRatioText?: string;
  splitUnitCode?: string;
} {
  if (!blockCanChange || line.lineKind === 'decoctionFee') {
    return { canChangeLot: false };
  }
  if (line.locationStorePickEnabled) {
    // 单框选批号×货位：有本库候选即可改；不再单独出货位下拉
    return {
      canChangeLot: Boolean(line.inventoryCandidates?.length),
      locationStorePickEnabled: true,
      locationStoreOptions: line.locationStoreOptions,
      inventoryCandidates: line.inventoryCandidates,
      dispenseLocationId: line.dispenseLocationId,
      unitCode: line.unitCode,
      unitText: line.unitText,
      packageUnitCode: line.packageUnitCode,
      packageUnitRatio: line.packageUnitRatio,
      packageSplitRatioText: line.packageSplitRatioText,
      splitUnitCode: line.splitUnitCode,
    };
  }
  const opts = line.inventoryPickOptions;
  if (!opts?.length) {
    return { canChangeLot: false };
  }
  return { canChangeLot: true, lotPickOptions: opts };
}

/**
 * 笺面「发放药房」只取发放行库位名（接口 dispenseLocationName），
 * 不用库存下拉选中项——下拉含模板候选多库房，默认第一项常与发放行不一致。
 */
function resolveDispensePharmacyLabel(line: DispensePrescriptionLine): string {
  return displayOrDash(line.pharmacy);
}

/** 基础信息「发放药房」：去掉「 / 批号 xxx」后缀，仅保留药房名 */
function toPharmacyNameOnly(pharmacyLabel: string): string {
  const t = pharmacyLabel.trim();
  if (!t || t === '—') return '—';
  const cut = t.indexOf(' / 批号');
  if (cut > 0) return t.slice(0, cut).trim() || '—';
  return t;
}

/**
 * 中药笺面四列网格：药名+克数，右上角附特殊煎法（与打印模版 tcmHerbRows.note* 一致）。
 * 优先用处方块已装配网格；缺失时按明细行 quantity / dosageInstructionText 兜底。
 */
function resolveHerbGridRows(block: DispensePrescriptionBlock): TcmHerbGridDisplayRow[] {
  const source = block.tcmHerbGridRows ?? [];
  if (source.length > 0) {
    return source.map((row) => ({
      col1: row.col1,
      note1: row.note1 ?? '',
      col2: row.col2,
      note2: row.note2 ?? '',
      col3: row.col3,
      note3: row.note3 ?? '',
      col4: row.col4,
      note4: row.note4 ?? '',
    }));
  }
  // 兜底：药材行「药名 + 数量」拼成四列，附带特殊煎法
  const cells = (block.items ?? [])
    .filter((line) => line.lineKind !== 'decoctionFee')
    .map((line) => {
      const name = String(line.itemName ?? '').trim();
      const qty = String(line.quantity ?? '').trim();
      if (!name || name === '—') {
        return null;
      }
      const herbDisplay = qty && qty !== '—' ? `${name} ${qty}` : name;
      const rawNote = String(line.dosageInstructionText ?? '').trim();
      const decoctionNote =
        rawNote && rawNote !== '—' ? (rawNote.startsWith('(') ? rawNote : `(${rawNote})`) : '';
      return { herbDisplay, decoctionNote };
    })
    .filter((cell): cell is { herbDisplay: string; decoctionNote: string } => cell != null);
  const gridRows: TcmHerbGridDisplayRow[] = [];
  for (let i = 0; i < cells.length; i += 4) {
    gridRows.push({
      col1: cells[i]?.herbDisplay ?? '',
      note1: cells[i]?.decoctionNote ?? '',
      col2: cells[i + 1]?.herbDisplay ?? '',
      note2: cells[i + 1]?.decoctionNote ?? '',
      col3: cells[i + 2]?.herbDisplay ?? '',
      note3: cells[i + 2]?.decoctionNote ?? '',
      col4: cells[i + 3]?.herbDisplay ?? '',
      note4: cells[i + 3]?.decoctionNote ?? '',
    });
  }
  return gridRows;
}

/**
 * 将待发药队列患者 + 处方块组装为发药单数据。
 * 明细字段与列表明细对齐；金额按明细行 amount 累加（元，保留两位）。
 */
export function buildPrescriptionSheetData(
  patient: DispenseQueuePatient,
  block: DispensePrescriptionBlock,
  options?: BuildPrescriptionSheetDataOptions,
): PrescriptionSheetData {
  const hospitalName = options?.hospitalName ?? '医疗机构';
  // 文案字段统一 String 再 trim，避免住院号/年龄等接口 number 直接 .trim 抛错把笺面整页打空
  const str = (raw: null | number | string | undefined) => String(raw ?? '').trim();
  // 费用性质：接口（处方块）优先；未返回时补偿取患者队列费用性质；再空回落自费
  const feeNatureLabel =
    str(options?.feeNatureLabel) ||
    str(block.feeNatureLabel) ||
    str(patient.feeNatureLabel) ||
    '自费';
  // 就诊类型：处方块 encounterMedicationTypeText（med_type）；无则笺面仍展示费用性质
  const visitTypeLabel = str(block.visitTypeLabel) || undefined;
  const isHerbal = block.rxType === 'herbal';
  const items = block.items ?? [];

  let diagnosis: string;
  if (isHerbal) {
    diagnosis = str(options?.tcmDiagnosisText) || '—';
  } else {
    // 西药方头：同方各明细诊断去重后顿号拼接（并集展示）
    diagnosis = unionDiagnosisDisplayNamesOrDash(...items.map((line) => line.diagnosis));
  }

  const settledDrugTotal = sumMoneyThenSettle(items.map((line) => amountToSumNumber(line.amount)));
  // 中药代煎费：与药材金额一并计入笺面合计（金额文案可能是 number）
  const decoctionAmountRaw = isHerbal ? str(block.decoctionChargeAmountLabel) || undefined : undefined;
  const decoctionAmountNum = amountToSumNumber(decoctionAmountRaw);
  const settledTotal = sumMoneyThenSettle([settledDrugTotal, decoctionAmountNum]);
  const showDecoction =
    isHerbal && (block.sufferingFlag === true || Boolean(decoctionAmountRaw));
  const decoctionActivityName = showDecoction
    ? str(block.decoctionActivityName) || '代煎中药'
    : undefined;
  const decoctionChargeAmountLabel = showDecoction ? decoctionAmountRaw || '—' : undefined;
  const decoctionChargeQuantityLabel = showDecoction
    ? str(block.decoctionChargeQuantityLabel) || undefined
    : undefined;

  // 西药按明细行展开；中药笺面用四列饮片网格，不走明细行版式
  const blockCanChangeLot = blockAllowsLotChange(block.status);
  const preferServerTrace = block.status === 'completed';
  const lines: PrescriptionSheetLine[] = isHerbal
    ? []
    : items.map((line) => {
        const freq = str(line.freq);
        const dosage = str(line.dosageInstructionText);
        const lotPick = resolveLineLotPick(line, blockCanChangeLot);
        // 已发：只展示落库码；待发才允许本地扫码缓存盖住
        const traceRaw = preferServerTrace
          ? line.traceCode
          : options?.traceCodeByLineId?.[line.id] || line.traceCode;
        return {
          dispenseId: line.id,
          itemName: displayOrDash(line.itemName),
          quantity: displayOrDash(line.quantity),
          spec: displayOrDash(line.spec),
          // 包装↔拆零：规格后展示（与列表明细同源）
          packageSplitRatioText: str(line.packageSplitRatioText) || undefined,
          dosageInstructionText: dosage || undefined,
          batchNo: displayOrDash(line.batchNo),
          unitPrice: displayOrDash(line.unitPrice),
          traceCode: displayOrDash(traceRaw),
          factory: displayOrDash(line.factory),
          usage: freq && freq !== '—' ? freq : undefined,
          remainingStockText: displayOrDash(line.remainingStockText),
          // 开药 FIFO 货位：默认回显；有货位才带名
          locationStoreId: toOptionalIdString(line.locationStoreId),
          locationStoreName: sanitizeStoreDisplayName(line.locationStoreName),
          ...lotPick,
        };
      });
  const tcmHerbGridRows = isHerbal ? resolveHerbGridRows(block) : undefined;

  // 库存弹窗：只读查看本库存量（不含代煎费）。有候选按品×批×货位分行；改批号只在笺面单框完成
  const stockLines: PrescriptionSheetStockLine[] = [];
  for (const line of items) {
    if ((line.lineKind ?? 'medication') !== 'medication') continue;
    const candidates = line.inventoryCandidates;
    if (candidates && candidates.length > 0) {
      for (const inv of candidates) {
        const storeId = toOptionalIdString(inv.locationStoreId);
        const storeName = sanitizeStoreDisplayName(inv.locationStoreName) || '';
        stockLines.push({
          dispenseId: line.id,
          itemName: displayOrDash(line.itemName),
          batchNo: String(inv.lotNumber ?? '').trim() || displayOrDash(line.batchNo),
          // 有货位 id 且有真名才带；无货位空串（住院/门诊同源）
          locationStoreName: storeId && storeName ? storeName : '',
          remainingStockText: formatInventoryLotRemainingText(inv, {
            unitCode: line.unitCode,
            unitText: line.unitText,
            packageUnitCode: line.packageUnitCode,
            packageUnitRatio: line.packageUnitRatio,
            packageSplitRatioText: line.packageSplitRatioText,
            splitUnitCode: line.splitUnitCode,
          }),
          canChangeLot: false,
        });
      }
      continue;
    }
    // 无候选：回落行上已锚定批号/剩余（只读）
    const storeId = toOptionalIdString(line.locationStoreId);
    const storeName = sanitizeStoreDisplayName(line.locationStoreName) || '';
    stockLines.push({
      dispenseId: line.id,
      itemName: displayOrDash(line.itemName),
      remainingStockText: displayOrDash(line.remainingStockText),
      batchNo: displayOrDash(line.batchNo),
      locationStoreName: storeId && storeName ? storeName : '',
      canChangeLot: false,
    });
  }
  // 有真实货位名才出货位列（药房无货位 / 行上无名 → 不显示）；不依赖门诊 locationStorePickEnabled
  const stockShowLocationStoreColumn = stockLines.some((row) =>
    Boolean(String(row.locationStoreName ?? '').trim()),
  );

  // 发放药房：按发放行库位名去重（与 med_medication_dispense.location_id 一致）
  const pharmacyUniques: string[] = [];
  for (const line of items) {
    const label = toPharmacyNameOnly(resolveDispensePharmacyLabel(line));
    if (label === '—' || pharmacyUniques.includes(label)) continue;
    pharmacyUniques.push(label);
  }
  const dispensePharmacyLabel = pharmacyUniques.length > 0 ? pharmacyUniques.join('、') : '—';

  // 笺面签名区与打印 PrintData 同源：开单/调配/发药/划价（划价=收费人，禁止回落开单医生）
  const orderingDoctorName = str(block.doctorName) || '—';
  const preparerName = str(block.preparerPractitionerName) || str(options?.preparerName) || '—';
  const dispenserName =
    str(block.dispensingPractitionerName) || str(options?.dispenserName) || '—';
  const pricingName = str(block.pricingPractitionerName) || str(options?.pricingClerkName) || '—';
  // 手机号：处方块（发药 slip）优先，其次队列患者（医生站）
  const patientPhone = str(block.patientPhone) || str(patient.patientPhone) || '—';

  return {
    rxType: block.rxType,
    status: block.status,
    statusLabel: blockStatusToLabel(block.status),
    documentTitle: str(options?.documentTitle) || (isHerbal ? '中药发药单' : '发药单'),
    hospitalName,
    prescriptionTypeLine1: str(block.prescriptionTypeLine1) || undefined,
    prescriptionTypeLine2: str(block.prescriptionTypeLine2) || undefined,
    prescriptionNo: str(block.rxNo) || '—',
    patientName: str(patient.patientName) || '—',
    patientAgeLabel: str(patient.ageLabel) || '—',
    patientGenderLabel: str(patient.genderLabel) || '—',
    deptName: str(block.deptName) || '—',
    feeNatureLabel,
    visitTypeLabel,
    prescriptionDate: toDatePart(block.issuedAt),
    // 住院 visitNo=住院号，可能被序列化成 number；禁止直接 .trim
    outpatientNoLabel: str(patient.visitNo) || '—',
    prescribingDoctorName: orderingDoctorName,
    diagnosis,
    patientPhone,
    dispensePharmacyLabel,
    stockLines,
    stockShowLocationStoreColumn,
    lines,
    tcmHerbGridRows,
    tcmUsageText: isHerbal ? str(block.tcmUsageText) || undefined : undefined,
    decoctionActivityName,
    decoctionChargeAmountLabel,
    decoctionChargeQuantityLabel,
    footerDoctorName: orderingDoctorName,
    footerDispensingName: preparerName,
    footerDeliverName: dispenserName,
    totalAmountLabel: formatMoneyYuan(settledTotal),
    footerPricingClerkName: pricingName,
  };
}
