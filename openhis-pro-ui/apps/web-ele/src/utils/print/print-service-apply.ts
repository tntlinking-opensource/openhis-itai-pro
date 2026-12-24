import type { ServiceRequestDetailSummaryDto } from '#/api/doctor-station/advice.types';
import type { TerminologyOptionDto } from '#/api/doctor-station/advice.types';
import type { EncounterDiagnosisRowDto } from '#/api/doctor-station/diagnosis.types';
import type { NurseStationTreatmentLineDto } from '#/api/outpatient-nurse-station/outpatient-nurse-station.types';
import type { AdviceRowItem } from '#/views/outpatient/doctor-station/advice/services/advice.types';
import type {
  ServiceApplyBoundConsumable,
  ServiceApplyKind,
  ServiceApplyPatientSummary,
  ServiceApplySelectedItem,
} from '#/views/outpatient/doctor-station/service-apply/service-apply.types';

import { BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION } from '#/constants/domain/built-in-activity-definition';
import { GUIDANCE_EXAM_APPLY_MERGE_BY_PRESCRIPTION_NO } from '#/utils/print/service-apply-guidance-merge.config';
import {
  SERVICE_APPLY_BODY_STRUCTURE_TABLE,
  SERVICE_APPLY_SPECIMEN_TABLE,
} from '#/utils/service-apply-display';
import {
  SERVICE_APPLY_CATEGORY_BY_KIND,
  SERVICE_APPLY_KIND_LABEL,
} from '#/views/outpatient/doctor-station/service-apply/service-apply.constants';
import { buildServiceApplyDiagnosisOptions } from '#/views/outpatient/doctor-station/service-apply/service-apply.service';
import {
  isAdviceRowBoundConsumableFromService,
  rowLooksDraftForSign,
} from '#/views/outpatient/doctor-station/advice/services/advice-row';

import type { ExaminationPrintSource } from './mappers/examination-print';
import type { TestPrintSource } from './mappers/test-print';
import type { ServiceApplyPaperSize } from './service-apply-paper-preference';
import {
  SERVICE_CATEGORY_PROOF,
  SERVICE_CATEGORY_TEST,
  SERVICE_CATEGORY_TREATMENT,
} from './constants/service-request-category-codes';
import { expandActivityDefinitionChildrenForPrint } from './expand-activity-definition-children-for-print';
import { normalizeServiceApplyPrintJson } from './normalize-service-apply-print-json';
import {
  isBloodCollectionFeePrintItem,
  isVenousBloodCollectionPrintItem,
} from './nurse-station-print-targets';
import { resolvePrintHospitalName } from './resolve-print-hospital-name';
import { PRINT_SCENARIO, print } from './runtime';
import { PRINT_ERROR_CODE } from './runtime/types';
import {
  getServiceApplyPaperSizePreference,
  SERVICE_APPLY_PAPER_SIZE,
} from './service-apply-paper-preference';

/** 用户在选机/纸张弹窗点叉或取消后，中断后续批量打印 */
function isPrintUserCancelled(result: { errorCode?: string; ok: boolean }): boolean {
  return !result.ok && result.errorCode === PRINT_ERROR_CODE.USER_CANCELLED;
}

/** 申请单整单号前缀（与后端 AggregateTypeConstants.REQUISITION_APPLICATION 一致） */
const APPLY_FORM_NO_PREFIX = 'AR';

export interface ServiceApplyPrintMeta {
  departmentName?: string;
  hospitalName?: string;
  orderingPractitionerName?: string;
}

export interface SchedulePrintServiceApplyFormsOptions {
  applyKind: ServiceApplyKind;
  encounterId: string;
  patientId: string;
  prescriptionNo: string;
  patient: ServiceApplyPatientSummary;
  items: ServiceApplySelectedItem[];
  performOrgId: string;
  performOrgName: string;
  encounterDiagnosisIds: string[];
  encounterDiagnosisRows: EncounterDiagnosisRowDto[];
  bodyStructureOptions: TerminologyOptionDto[];
  specimenDefinitionOptions: TerminologyOptionDto[];
  printMeta?: ServiceApplyPrintMeta;
  /** 申请单纸张；缺省时读本地偏好，并在打印机弹窗中可选 */
  paperSize?: ServiceApplyPaperSize;
  /** 为 false 时打印机弹窗不展示纸张（用 paperSize 或默认 A4） */
  askPaperSize?: boolean;
}

export interface PrintServiceApplyFromAdviceRowsOptions {
  encounterId: string;
  patientId: string;
  patient: ServiceApplyPatientSummary;
  rows: AdviceRowItem[];
  /**
   * 医生站：绑定耗材 / 采血费等附属行（不在勾选主行内）。
   * 按 basedOn 挂到对应申请单；无锚点（独立采血费）并入第一张检验单。
   */
  companionRows?: AdviceRowItem[];
  printMeta?: ServiceApplyPrintMeta;
  /** 申请单纸张；缺省时读本地偏好，并在打印机弹窗中可选 */
  paperSize?: ServiceApplyPaperSize;
  /** 为 false 时打印机弹窗不展示纸张（用 paperSize 或默认 A4） */
  askPaperSize?: boolean;
}

/** 门诊护士站：按患者处置单诊疗行直打检查/检验/治疗申请单 */
export interface PrintServiceApplyFromNurseTreatmentLinesOptions {
  applyKind: ServiceApplyKind;
  encounterId: string;
  patientId?: string;
  patient: ServiceApplyPatientSummary;
  /** 当前就诊处置单 serviceLines（不按勾选过滤，按类目全打） */
  serviceLines: NurseStationTreatmentLineDto[];
  /**
   * 导诊：绑定耗材等附属行（无执行科室）。
   * mergeByApplyKind 时并入同张申请单；不单独成单、不计入「有无可打」判断。
   */
  companionLines?: NurseStationTreatmentLineDto[];
  printMeta?: ServiceApplyPrintMeta;
  /** 开单日期展示（缺省取当天） */
  orderDateText?: string;
  /**
   * 导诊台：同一检查/检验/治疗类目且同一执行科室合并一张。
   * 院点检查另开 `GUIDANCE_EXAM_APPLY_MERGE_BY_PRESCRIPTION_NO` 时按 AR 合打（CT↔DR）。
   * 护士站默认仍按 AR 单号合单，无 AR 则按 requestId 逐张。
   */
  mergeByApplyKind?: boolean;
  /** 申请单纸张；缺省时读本地偏好，并在打印机弹窗中可选 */
  paperSize?: ServiceApplyPaperSize;
  /** 为 false 时打印机弹窗不展示纸张（用 paperSize 或默认 A4） */
  askPaperSize?: boolean;
}

function str(value: null | number | string | undefined): string {
  if (value === null || value === undefined) {
    return '';
  }
  return String(value).trim();
}

function formatServiceApplyOrderDateText(): string {
  const now = new Date();
  const year = now.getFullYear();
  const month = `${now.getMonth() + 1}`.padStart(2, '0');
  const day = `${now.getDate()}`.padStart(2, '0');
  return `${year}年${month}月${day}日`;
}

function formatAdviceStartTimeToOrderDateText(startTime: string): string {
  const trimmed = str(startTime);
  if (!trimmed) {
    return formatServiceApplyOrderDateText();
  }
  const match = trimmed.match(/^(\d{4})-(\d{2})-(\d{2})/);
  if (match) {
    return `${match[1]}年${match[2]}月${match[3]}日`;
  }
  return trimmed;
}

function resolveDiagnosisText(
  encounterDiagnosisIds: string[],
  encounterDiagnosisRows: SchedulePrintServiceApplyFormsOptions['encounterDiagnosisRows'],
): string {
  const selectedIds = (encounterDiagnosisIds ?? []).map((id) => str(id)).filter(Boolean);
  if (selectedIds.length === 0) {
    return '';
  }
  const options = buildServiceApplyDiagnosisOptions(encounterDiagnosisRows);
  return selectedIds
    .map((id) => options.find((item) => item.value === id)?.label ?? '')
    .filter(Boolean)
    .join('、');
}

function formatServiceRequestDetailDisplayText(
  details: ServiceRequestDetailSummaryDto[] | null | undefined,
): string {
  if (!details?.length) {
    return '';
  }
  return details
    .map((item) => {
      const name = str(item.targetDisplayName);
      const remark = str(item.remark);
      if (name && remark) {
        return `${name}（${remark}）`;
      }
      return name || remark;
    })
    .filter((part) => part.length > 0)
    .join('、');
}

function inferServiceApplyKindFromAdviceRow(row: AdviceRowItem): ServiceApplyKind | null {
  const code = str(row.catalogCategoryCode).toUpperCase();
  if (code === SERVICE_APPLY_CATEGORY_BY_KIND.lab || code === '22') {
    return 'lab';
  }
  if (code === SERVICE_APPLY_CATEGORY_BY_KIND.exam || code === '23') {
    return 'exam';
  }
  if (code === SERVICE_APPLY_CATEGORY_BY_KIND.treatment || code === '21') {
    return 'treatment';
  }
  const table = str(row.serviceRequestDetails?.[0]?.targetTable);
  if (table === SERVICE_APPLY_SPECIMEN_TABLE) {
    return 'lab';
  }
  if (table === SERVICE_APPLY_BODY_STRUCTURE_TABLE) {
    return 'exam';
  }
  return null;
}

/** 打印场景：检验/检查按纸张选 A4 或 A5 模板；治疗复用检查场景 */
function resolveServiceApplyPrintScenario(
  applyKind: ServiceApplyKind,
  paperSize: ServiceApplyPaperSize,
) {
  const useA5 = paperSize === SERVICE_APPLY_PAPER_SIZE.a5;
  if (applyKind === 'lab') {
    return {
      scenarioCode: useA5 ? PRINT_SCENARIO.testPrintA5 : PRINT_SCENARIO.testPrint,
      jobName: `${SERVICE_APPLY_KIND_LABEL.lab}申请单`,
    };
  }
  return {
    scenarioCode: useA5 ? PRINT_SCENARIO.examinationPrintA5 : PRINT_SCENARIO.examinationPrint,
    jobName: `${SERVICE_APPLY_KIND_LABEL[applyKind]}申请单`,
  };
}

/** 解析初始纸张：显式入参 > 本地偏好 > A4（实际确认在打印机弹窗） */
function resolveInitialServiceApplyPaperSize(options: {
  paperSize?: ServiceApplyPaperSize;
  askPaperSize?: boolean;
}): ServiceApplyPaperSize {
  if (options.paperSize) {
    return options.paperSize;
  }
  if (options.askPaperSize === false) {
    return SERVICE_APPLY_PAPER_SIZE.a4;
  }
  return getServiceApplyPaperSizePreference();
}

/** 医嘱行是否为耗材（绑定耗材打印数量跟目录单位） */
function isAdviceRowDeviceForPrint(row: AdviceRowItem): boolean {
  if (isAdviceRowBoundConsumableFromService(row)) {
    return true;
  }
  const resourceType = str(row.resourceType).toUpperCase();
  if (resourceType === 'DEVICE') {
    return true;
  }
  return str(row.productTableName).toLowerCase().includes('device');
}

function adviceRowToSelectedItem(row: AdviceRowItem): ServiceApplySelectedItem {
  const details = row.serviceRequestDetails ?? [];
  const isDevice = isAdviceRowDeviceForPrint(row);
  // 列表 quantity 已是账单总量；执行次数单独展示字段，打印数量不再二次相乘
  return {
    rowKey: row.key,
    catalogRowKey: '',
    activityDefinitionId: str(row.productDefinitionId),
    activityName: str(row.adviceDisplayName) || str(row.content),
    activityBusNo: str(row.productBusNo) || undefined,
    quantity: row.listQuantity ?? 1,
    executionCount: 1,
    unitCode: str(row.listUnitCode),
    unitName: str(row.listUnitName) || undefined,
    unitPrice: 0,
    remark: row.remark,
    // 耗材打印数量跟目录单位（支/个）；诊疗仍用「次」
    printQuantityUseCatalogUnit: isDevice || undefined,
    detailItems: details
      .map((detail) => ({
        targetTable: str(detail.targetTable),
        targetId: str(detail.targetId),
        remark: str(detail.remark) || undefined,
      }))
      .filter((detail) => detail.targetTable && detail.targetId),
    packageChildren: row.packageChildren,
  };
}

/** 卡内带出项是否按耗材打印（缺省表名按耗材；activity 为采血费等） */
function isBoundConsumableDeviceForPrint(consumable: ServiceApplyBoundConsumable): boolean {
  const table = str(consumable.targetProductTableName).toLowerCase();
  if (table.includes('activity')) {
    return false;
  }
  if (consumable.readOnly === true) {
    return false;
  }
  if (str(consumable.targetItemBusNo) === BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION) {
    return false;
  }
  return true;
}

/**
 * 医生站签发打印：把卡内绑定耗材/采血费并入申请单项目行（与导诊同口径）。
 * 采血费等同目标跨主项只打一份；耗材按卡内行保留。
 */
function appendBoundConsumablesForPrint(
  items: ServiceApplySelectedItem[],
): ServiceApplySelectedItem[] {
  const boundLines: ServiceApplySelectedItem[] = [];
  const seenActivityKeys = new Set<string>();
  for (const item of items) {
    for (const consumable of item.boundConsumables ?? []) {
      const name = str(consumable.targetItemName);
      const targetId = str(consumable.targetItemId);
      if (!name && !targetId) {
        continue;
      }
      const isDevice = isBoundConsumableDeviceForPrint(consumable);
      if (!isDevice) {
        const activityKey =
          str(consumable.targetItemBusNo) || targetId || name || 'bound-activity';
        if (seenActivityKeys.has(activityKey)) {
          continue;
        }
        seenActivityKeys.add(activityKey);
      }
      let quantity = 1;
      if (
        consumable.quantity !== null &&
        consumable.quantity !== undefined &&
        Number.isFinite(consumable.quantity) &&
        consumable.quantity > 0
      ) {
        quantity = consumable.quantity;
      }
      boundLines.push({
        rowKey: `${item.rowKey}-bound-${str(consumable.key) || targetId || name}`,
        catalogRowKey: '',
        activityDefinitionId: targetId || item.activityDefinitionId,
        activityName: name || targetId,
        activityBusNo: str(consumable.targetItemBusNo) || undefined,
        quantity,
        executionCount: 1,
        unitCode: str(consumable.unitCode) || 'U',
        unitName: str(consumable.unitName) || undefined,
        unitPrice: 0,
        detailItems: [],
        printQuantityUseCatalogUnit: isDevice || undefined,
      });
    }
  }
  if (boundLines.length === 0) {
    return items;
  }
  return [...items, ...boundLines];
}

/**
 * 院点住院业务打印：申请单多子项时拆成子项行、不打父项；单子项仍打父项开立名。
 * 检验/检查/治疗等同；绑定耗材/采血费在拆子项前收集，再追加到打印行末尾。
 *
 * @param items 申请单已选行（页面仍是父项）
 * @param _applyKind 申请种类（保留入参；展开不再按种类收窄）
 * @return 打印用行
 */
function expandServiceApplyItemsForPrint(
  items: ServiceApplySelectedItem[],
  _applyKind?: ServiceApplyKind,
): ServiceApplySelectedItem[] {
  // 先收集绑定耗材/采血费，再对主项拆子项，避免子项重复带出
  const withBounds = appendBoundConsumablesForPrint(items);
  const boundOnly = withBounds.slice(items.length);
  const expandedMains = expandActivityDefinitionChildrenForPrint(
    items,
    (item) => item.packageChildren,
    (item, child, childIndex) => {
      const childName = str(child.childrenName);
      const childId = str(child.childrenId);
      let quantity = item.quantity;
      if (child.childrenNum !== null && child.childrenNum !== undefined && child.childrenNum > 0) {
        quantity = item.quantity * child.childrenNum;
      }
      return {
        ...item,
        rowKey: `${item.rowKey}-child-${childId || String(childIndex)}`,
        activityDefinitionId: childId || item.activityDefinitionId,
        activityName: childName || item.activityName,
        quantity,
        boundConsumables: undefined,
      };
    },
  );
  return boundOnly.length > 0 ? [...expandedMains, ...boundOnly] : expandedMains;
}

/**
 * 医生站列表打印：把绑定耗材/采血费挂到对应 AR 单。
 * 有 basedOn 时挂父诊疗所在单；无锚点（独立采血费）优先挂第一张检验单。
 */
function attachCompanionAdviceRowsToFormGroups(
  formGroups: Map<string, AdviceRowItem[]>,
  companionRows: AdviceRowItem[],
): void {
  const usable = companionRows.filter((row) => str(row.requestId) || str(row.key));
  if (usable.length === 0 || formGroups.size === 0) {
    return;
  }
  const requestIdToFormNo = new Map<string, string>();
  let firstLabFormNo = '';
  for (const [formNo, groupRows] of formGroups) {
    for (const row of groupRows) {
      const requestId = str(row.requestId);
      if (requestId) {
        requestIdToFormNo.set(requestId, formNo);
      }
      if (!firstLabFormNo && inferServiceApplyKindFromAdviceRow(row) === 'lab') {
        firstLabFormNo = formNo;
      }
    }
  }
  const fallbackFormNo = firstLabFormNo || formGroups.keys().next().value || '';
  if (!fallbackFormNo) {
    return;
  }
  const seen = new Set<string>();
  for (const companion of usable) {
    const dedupeKey = str(companion.key) || str(companion.requestId);
    if (!dedupeKey || seen.has(dedupeKey)) {
      continue;
    }
    seen.add(dedupeKey);
    const basedOn = str(companion.basedOnServiceRequestId);
    const targetFormNo = (basedOn && requestIdToFormNo.get(basedOn)) || fallbackFormNo;
    const bucket = formGroups.get(targetFormNo);
    if (bucket) {
      bucket.push(companion);
    }
  }
}

function buildFormPrintSource(
  options: SchedulePrintServiceApplyFormsOptions,
): ExaminationPrintSource & TestPrintSource {
  const meta = options.printMeta ?? {};
  return {
    applyKind: options.applyKind,
    hospitalName: str(meta.hospitalName) || resolvePrintHospitalName(),
    patientName: str(options.patient.patientName),
    genderEnumText: str(options.patient.genderText),
    ageText: str(options.patient.ageText),
    encounterNo: str(options.patient.encounterNo),
    departmentName: str(meta.departmentName),
    bedNo: '',
    orderingPractitionerName: str(meta.orderingPractitionerName),
    orderDateText: formatServiceApplyOrderDateText(),
    diagnosisText: resolveDiagnosisText(
      options.encounterDiagnosisIds,
      options.encounterDiagnosisRows,
    ),
    performOrgName: str(options.performOrgName),
    lines: [...options.items],
    bodyStructureOptions: options.bodyStructureOptions,
    specimenDefinitionOptions: options.specimenDefinitionOptions,
  };
}

/**
 * 同一申请单多项目合并一张打印（检查/治疗 / 检验；纸张 A4 或 A5）。
 * 纸张与打印机在同一弹窗选择（已记住则可跳过）。
 */
export async function printServiceApplyForms(options: SchedulePrintServiceApplyFormsOptions) {
  if (options.items.length === 0) {
    return [];
  }
  const paperSize = resolveInitialServiceApplyPaperSize(options);
  const showServiceApplyPaperSize = options.askPaperSize !== false && !options.paperSize;
  const { scenarioCode, jobName } = resolveServiceApplyPrintScenario(options.applyKind, paperSize);
  const encounterId = str(options.encounterId);
  const patientId = str(options.patientId);
  const prescriptionNo = str(options.prescriptionNo);
  const performOrgId = str(options.performOrgId);
  const source = buildFormPrintSource({
    ...options,
    items: expandServiceApplyItemsForPrint(options.items, options.applyKind),
  });
  const result = await print({
    scenarioCode,
    source,
    bizRef: {
      scenarioCode,
      encounterId,
      patientId,
      prescriptionNo,
      performOrgId,
      paperSize,
    },
    jobName,
    selectPrinter: 'auto',
    showServiceApplyPaperSize,
    serviceApplyPaperSize: paperSize,
    transformPrintJson: (printJson) => normalizeServiceApplyPrintJson(printJson),
  });
  return [result];
}

/** 开立医嘱列表：按申请单整单合并打印（同一 AR 单号多行 → 一张） */
export async function printServiceApplyFromAdviceRows(
  options: PrintServiceApplyFromAdviceRowsOptions,
) {
  const encounterId = str(options.encounterId);
  const patientId = str(options.patientId);
  const meta = options.printMeta ?? {};
  const printableRows = options.rows.filter(
    (row) => row.applyFormNo?.trim() && !rowLooksDraftForSign(row),
  );
  if (printableRows.length === 0) {
    return [];
  }

  let paperSize = resolveInitialServiceApplyPaperSize(options);
  const showServiceApplyPaperSize = options.askPaperSize !== false && !options.paperSize;

  const formGroups = new Map<string, AdviceRowItem[]>();
  for (const row of printableRows) {
    const formNo = str(row.applyFormNo);
    const bucket = formGroups.get(formNo);
    if (bucket) {
      bucket.push(row);
    } else {
      formGroups.set(formNo, [row]);
    }
  }
  // 医生站：绑定耗材/采血费并入对应 AR 单（与导诊 companionLines 同口径）
  attachCompanionAdviceRowsToFormGroups(formGroups, options.companionRows ?? []);

  const results = [];
  for (const [prescriptionNo, groupRows] of formGroups) {
    const applyKind = inferServiceApplyKindFromAdviceRow(groupRows[0]);
    if (!applyKind) {
      continue;
    }
    // 批量打印：上一张弹窗改过纸张时，按最新偏好对齐场景
    if (showServiceApplyPaperSize) {
      paperSize = getServiceApplyPaperSizePreference();
    }
    const { scenarioCode, jobName } = resolveServiceApplyPrintScenario(applyKind, paperSize);
    const headRow = groupRows[0];
    const diagnosisSummary = str(headRow.diagnosisSummary);
    const lines = expandServiceApplyItemsForPrint(
      groupRows.map((row) => adviceRowToSelectedItem(row)),
      applyKind,
    );
    const serviceRequestIds = [
      ...new Set(groupRows.map((row) => str(row.requestId)).filter((id) => id.length > 0)),
    ];
    const shared: ExaminationPrintSource & TestPrintSource = {
      applyKind,
      hospitalName: str(meta.hospitalName) || resolvePrintHospitalName(),
      patientName: str(options.patient.patientName),
      genderEnumText: str(options.patient.genderText),
      ageText: str(options.patient.ageText),
      encounterNo: str(options.patient.encounterNo),
      departmentName: str(meta.departmentName),
      bedNo: '',
      orderingPractitionerName: str(meta.orderingPractitionerName) || str(headRow.orderingDoctor),
      orderDateText: formatAdviceStartTimeToOrderDateText(headRow.startTime),
      diagnosisText: diagnosisSummary === '—' ? '' : diagnosisSummary,
      performOrgName: str(headRow.performOrgName),
      lines,
      lineDetailDisplayTexts: groupRows.map((row) =>
        formatServiceRequestDetailDisplayText(row.serviceRequestDetails),
      ),
    };
    const result = await print({
      scenarioCode,
      source: shared,
      bizRef: {
        scenarioCode,
        encounterId,
        patientId,
        prescriptionNo,
        performOrgId: str(headRow.performOrgId),
        serviceRequestIds,
        paperSize,
      },
      jobName,
      selectPrinter: 'auto',
      showServiceApplyPaperSize,
      serviceApplyPaperSize: paperSize,
      transformPrintJson: (printJson) => normalizeServiceApplyPrintJson(printJson),
    });
    results.push(result);
    if (isPrintUserCancelled(result)) {
      break;
    }
  }
  return results;
}

/** 申请种类 → 处置单 serviceCategoryCode（21 治疗 / 22 检验 / 23 检查） */
function resolveServiceCategoryCodeByApplyKind(applyKind: ServiceApplyKind): string {
  if (applyKind === 'lab') {
    return SERVICE_CATEGORY_PROOF;
  }
  if (applyKind === 'exam') {
    return SERVICE_CATEGORY_TEST;
  }
  return SERVICE_CATEGORY_TREATMENT;
}

/** 是否 AR 前缀申请单整单号 */
function isApplyFormPrescriptionNo(prescriptionNo?: null | string): boolean {
  const value = str(prescriptionNo);
  return value.length > 0 && value.startsWith(APPLY_FORM_NO_PREFIX);
}

/**
 * 申请单打印分组键。
 * 导诊默认：类目+执行科室一张；院点检查且开启 AR 合单时同 AR 一张（CT↔DR 共看）。
 * 护士站：同 AR 一张，无 AR 则按 requestId 一张。
 */
function resolveNurseServiceApplyPrintGroupKey(
  line: NurseStationTreatmentLineDto,
  options: Pick<
    PrintServiceApplyFromNurseTreatmentLinesOptions,
    'applyKind' | 'mergeByApplyKind'
  >,
): string {
  if (options.mergeByApplyKind) {
    // 院点检查：开立侧 CT↔DR 已同 AR，导诊按号合打，避免再按 CT室/DR室拆两张
    if (
      options.applyKind === 'exam' &&
      GUIDANCE_EXAM_APPLY_MERGE_BY_PRESCRIPTION_NO &&
      isApplyFormPrescriptionNo(line.prescriptionNo)
    ) {
      return `kind:${options.applyKind}:rx:${str(line.prescriptionNo)}`;
    }
    const orgKey = str(line.performOrgId) || 'none';
    return `kind:${options.applyKind}:org:${orgKey}`;
  }
  if (isApplyFormPrescriptionNo(line.prescriptionNo)) {
    return str(line.prescriptionNo);
  }
  return `sr:${str(line.requestId)}`;
}

/** 退费中/已退费行不打申请单 */
function isRefundedNurseTreatmentLine(line: NurseStationTreatmentLineDto): boolean {
  const display = str(line.displayStatusEnum).toUpperCase();
  if (display === 'REFUNDED' || display === 'REFUNDING') {
    return true;
  }
  const charge = str(line.chargeStatusEnum).toUpperCase();
  return charge === 'REFUNDED' || charge === 'REFUNDING';
}

/**
 * 护士站处置单中可打申请单的诊疗行（与打印过滤一致）。
 * 有 requestId、类目匹配、非退费；采血费随检验单打印；静脉采血并入检验单、不打治疗单。
 */
export function listPrintableNurseServiceApplyLines(
  serviceLines: NurseStationTreatmentLineDto[] | null | undefined,
  applyKind: ServiceApplyKind,
): NurseStationTreatmentLineDto[] {
  const categoryCode = resolveServiceCategoryCodeByApplyKind(applyKind);
  return (serviceLines ?? []).filter((line) => {
    if (!str(line.requestId)) {
      return false;
    }
    if (isRefundedNurseTreatmentLine(line)) {
      return false;
    }
    if (isVenousBloodCollectionPrintItem(line.itemName)) {
      return applyKind === 'lab';
    }
    // 采血费：导诊/护士站均并入检验申请单（不再单独成单排除）
    if (isBloodCollectionFeePrintItem(line.itemCode) || isBloodCollectionFeeByName(line.itemName)) {
      return applyKind === 'lab';
    }
    if (str(line.serviceCategoryCode) !== categoryCode) {
      return false;
    }
    return true;
  });
}

/** 按项目名识别采血费（收费行常无目录 bus_no） */
function isBloodCollectionFeeByName(itemName?: null | string): boolean {
  return str(itemName).includes('采血费');
}

/**
 * 导诊合单：无执行科室的检验附属行（采血费等）并入已有执行科室的那张单，避免单独出一张纸。
 */
function coalesceOrphanPerformOrgLines(
  formGroups: Map<string, NurseStationTreatmentLineDto[]>,
  applyKind: ServiceApplyKind,
): void {
  const orphanKey = `kind:${applyKind}:org:none`;
  const orphanLines = formGroups.get(orphanKey);
  if (!orphanLines?.length) {
    return;
  }
  const targetKeys = [...formGroups.keys()].filter((key) => key !== orphanKey);
  if (targetKeys.length === 0) {
    return;
  }
  // 有多执行科室时挂到第一张有科室的单，避免采血费重复印在每张上
  const targetKey = targetKeys[0];
  const target = formGroups.get(targetKey);
  if (!target) {
    return;
  }
  target.push(...orphanLines);
  formGroups.delete(orphanKey);
}

/**
 * 导诊：把绑定耗材并入申请单（与同执行科室内容同一张纸）。
 * 无 basedOn 时挂到第一张有内容的单，避免多执行科室时耗材重复打印。
 */
function attachCompanionLinesToFormGroups(
  formGroups: Map<string, NurseStationTreatmentLineDto[]>,
  companionLines: NurseStationTreatmentLineDto[],
): void {
  const usable = companionLines.filter(
    (line) => str(line.requestId) && !isRefundedNurseTreatmentLine(line),
  );
  if (usable.length === 0 || formGroups.size === 0) {
    return;
  }
  const firstKey = formGroups.keys().next().value;
  if (!firstKey) {
    return;
  }
  const target = formGroups.get(firstKey);
  if (!target) {
    return;
  }
  target.push(...usable);
}

/** 当前患者是否有可打印的检查/检验/治疗申请单 */
export function hasPrintableNurseServiceApply(
  serviceLines: NurseStationTreatmentLineDto[] | null | undefined,
  applyKind: ServiceApplyKind,
): boolean {
  return listPrintableNurseServiceApplyLines(serviceLines, applyKind).length > 0;
}

/** 处置单诊疗行 → 申请单打印行 */
function nurseTreatmentLineToSelectedItem(
  line: NurseStationTreatmentLineDto,
): ServiceApplySelectedItem {
  const details = line.serviceRequestDetails ?? [];
  const quantityRaw = line.quantity;
  let quantity = 1;
  if (quantityRaw !== null && quantityRaw !== undefined && String(quantityRaw).trim() !== '') {
    const n = typeof quantityRaw === 'number' ? quantityRaw : Number(String(quantityRaw).trim());
    if (Number.isFinite(n) && n > 0) {
      quantity = n;
    }
  }
  const isDeviceCompanion = str(line.requestTable).toLowerCase().includes('device');
  return {
    rowKey: str(line.requestId) || `sr-${str(line.itemName)}`,
    catalogRowKey: '',
    activityDefinitionId: str(line.activityDefinitionId),
    activityName: str(line.itemName),
    quantity,
    executionCount: 1,
    unitCode: str(line.unitCode),
    unitName: str(line.unitName) || undefined,
    unitPrice: 0,
    remark: str(line.remark) || undefined,
    // 耗材打印数量跟目录单位（支/个）；诊疗仍用「次」
    printQuantityUseCatalogUnit: isDeviceCompanion || undefined,
    detailItems: details
      .map((detail) => ({
        targetTable: str(detail.targetTable),
        targetId: str(detail.targetId),
        remark: str(detail.remark) || undefined,
      }))
      .filter((detail) => detail.targetTable && detail.targetId),
    packageChildren: line.packageChildren ?? undefined,
  };
}

/**
 * 门诊护士站：按患者处置单直打检查/检验/治疗申请单。
 * 不按勾选过滤；同 AR 单号多行合并一张；无 AR 时按 requestId 逐张。
 * 导诊台传 mergeByApplyKind 时，同类目且同一执行科室合并一张；采血费/绑定耗材并入同张。
 */
export async function printServiceApplyFromNurseTreatmentLines(
  options: PrintServiceApplyFromNurseTreatmentLinesOptions,
) {
  const encounterId = str(options.encounterId);
  const patientId = str(options.patientId);
  const meta = options.printMeta ?? {};
  const kindLabel = SERVICE_APPLY_KIND_LABEL[options.applyKind];
  const printableLines = listPrintableNurseServiceApplyLines(
    options.serviceLines,
    options.applyKind,
  );
  if (printableLines.length === 0) {
    return [];
  }

  let paperSize = resolveInitialServiceApplyPaperSize(options);
  const showServiceApplyPaperSize = options.askPaperSize !== false && !options.paperSize;
  const fallbackOrderDateText = formatAdviceStartTimeToOrderDateText(options.orderDateText ?? '');

  const formGroups = new Map<string, NurseStationTreatmentLineDto[]>();
  for (const line of printableLines) {
    const formNo = resolveNurseServiceApplyPrintGroupKey(line, options);
    const bucket = formGroups.get(formNo);
    if (bucket) {
      bucket.push(line);
    } else {
      formGroups.set(formNo, [line]);
    }
  }
  // 导诊：无执行科室的采血费并入有科室的同张；绑定耗材挂到各执行科室单
  if (options.mergeByApplyKind) {
    coalesceOrphanPerformOrgLines(formGroups, options.applyKind);
    attachCompanionLinesToFormGroups(formGroups, options.companionLines ?? []);
  }

  const results = [];
  for (const [groupKey, groupLines] of formGroups) {
    if (showServiceApplyPaperSize) {
      paperSize = getServiceApplyPaperSizePreference();
    }
    const { scenarioCode, jobName } = resolveServiceApplyPrintScenario(
      options.applyKind,
      paperSize,
    );
    const headLine = groupLines[0];
    if (!headLine) {
      continue;
    }
    const prescriptionNo = isApplyFormPrescriptionNo(headLine.prescriptionNo)
      ? str(headLine.prescriptionNo)
      : '';
    const lines = expandServiceApplyItemsForPrint(
      groupLines.map((line) => nurseTreatmentLineToSelectedItem(line)),
      options.applyKind,
    );
    const serviceRequestIds = [
      ...new Set(groupLines.map((line) => str(line.requestId)).filter((id) => id.length > 0)),
    ];
    const shared: ExaminationPrintSource & TestPrintSource = {
      applyKind: options.applyKind,
      hospitalName: str(meta.hospitalName) || resolvePrintHospitalName(),
      patientName: str(options.patient.patientName),
      genderEnumText: str(options.patient.genderText),
      ageText: str(options.patient.ageText),
      encounterNo: str(options.patient.encounterNo),
      departmentName: str(meta.departmentName),
      bedNo: '',
      orderingPractitionerName: str(meta.orderingPractitionerName),
      orderDateText: fallbackOrderDateText,
      diagnosisText: '',
      performOrgName: str(headLine.performOrgName),
      lines,
      lineDetailDisplayTexts: groupLines.map((line) =>
        formatServiceRequestDetailDisplayText(line.serviceRequestDetails),
      ),
    };
    const result = await print({
      scenarioCode,
      source: shared,
      bizRef: {
        scenarioCode,
        encounterId,
        patientId,
        prescriptionNo: prescriptionNo || groupKey,
        serviceRequestIds,
        paperSize,
      },
      jobName: jobName || `${kindLabel}申请单`,
      selectPrinter: 'auto',
      showServiceApplyPaperSize,
      serviceApplyPaperSize: paperSize,
      transformPrintJson: (printJson) => normalizeServiceApplyPrintJson(printJson),
    });
    results.push(result);
    if (isPrintUserCancelled(result)) {
      break;
    }
  }
  return results;
}
