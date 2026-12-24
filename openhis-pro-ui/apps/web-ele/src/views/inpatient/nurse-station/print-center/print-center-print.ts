import type { NurseStationModulePatient } from '../components/nurse-station-module-patient.types';
import type { PrintDocType, PrintPendingRow } from './print-center.types';

import { ElMessage } from 'element-plus';
import dayjs from 'dayjs';

import type { NurseStationCostDetailStatusFilter } from '#/api/inpatient/nurse-station/inpatient-nurse-station-cost-detail.types';
import { httpListPatientAllergyHistory } from '#/api/clinical/patient-allergy-history.http';
import { resolvePrintScenarioLabel } from '#/utils/print/constants/print-scenario-labels';
import { printInfusionLabel } from '#/utils/print/print-nurse-station';
import { print, PRINT_SCENARIO } from '#/utils/print/runtime';
import type { PrintResult } from '#/utils/print/runtime/types';
import {
  groupPrintPendingSpecimenBarcodeRows,
  isBloodCollectionFeePrintItem,
  resolveSpecimenBarcodeLabelCount,
} from '#/utils/print/nurse-station-print-targets';
import { normalizeOralMedSheetPrintJson } from '#/utils/print/normalize-oral-med-sheet-print-json';
import { normalizeSpecimenBarcodePrintJson } from '#/utils/print/normalize-specimen-barcode-print-json';
import { resolveInfusionLabelPrintTimesPerDay } from '#/utils/print/mappers/outpatient-infusion-label';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { ORAL_MED_SHEET_SPLIT_TCM_SHEETS } from '#/views/inpatient/nurse-station/print-center/oral-med-sheet-print.config';

import {
  buildDispenseSheetPrintSource,
  buildDispenseSummaryPrintSource,
  buildPharmacyDispenseSummaryPrintSource,
  buildFeeDetailPrintSource,
  buildFeeListPrintSource,
  buildInfusionPrintSource,
  buildLongOrderPrintSource,
  buildNursingRecordPrintSource,
  buildOralMedLabelPrintSource,
  buildOrderDispenseSheetPrintSource,
  buildOralMedSheetPrintSource,
  buildPatrolCardPrintSource,
  buildBedCardPrintSource,
  buildServiceApplyPrintSources,
  buildTempOrderPrintSource,
  buildWristbandPrintSource,
  resolvePatient,
  type InpatientServiceApplyPrintKind,
  type OrderPrintDataSource,
  type TempOrderPrintRowScope,
} from '#/views/inpatient/nurse-station/print-center/build-print-source';
import type { TempOrderSurgeryAnesthFilter } from './doc-registry';
import { buildInfusionPrintListRowKey } from './enrich-printed-status';

/** 打印中心检查/检验/治疗申请单 → 场景码与任务名前缀 */
function resolveServiceApplyPrintJob(docType: PrintDocType): {
  jobPrefix: string;
  kind: InpatientServiceApplyPrintKind;
  scenarioCode: string;
} | null {
  if (docType === 'exam_apply') {
    return {
      kind: 'exam',
      scenarioCode: PRINT_SCENARIO.ipExamApplyPrint,
      jobPrefix: '住院检查单',
    };
  }
  if (docType === 'lab_apply') {
    return {
      kind: 'lab',
      scenarioCode: PRINT_SCENARIO.ipLabApplyPrint,
      jobPrefix: '住院检验单',
    };
  }
  if (docType === 'treatment_apply') {
    return {
      kind: 'treatment',
      scenarioCode: PRINT_SCENARIO.ipExamApplyPrint,
      jobPrefix: '住院治疗申请单',
    };
  }
  return null;
}

/**
 * 已对接 print() 模板的单据。
 * 体温单暂无打印模板，其余单据均可走真实打印链路。
 */
export const PRINT_CENTER_WIRED_DOC_TYPES: readonly PrintDocType[] = [
  'patrol_card',
  'wristband',
  'bed_card',
  'infusion_label',
  'oral_med_label',
  'exam_apply',
  'lab_apply',
  'treatment_apply',
  'specimen_barcode',
  'nursing_record',
  'long_order',
  'temp_order',
  'fee_list',
  'fee_detail',
  'dispense_summary',
  'dispense_sheet',
  'order_dispense_sheet',
  'oral_med_sheet',
] as const;

/** 腕带过敏史：按患者缓存摘要，避免批量打印重复请求 */
async function loadWristbandAllergyText(
  patient: NurseStationModulePatient | undefined,
  cache: Map<string, string>,
): Promise<string> {
  const patientId = preserveApiIdForRequest(patient?.patientId);
  const encounterId = preserveApiIdForRequest(patient?.id);
  if (!patientId || !encounterId) {
    return '未登记';
  }
  const cached = cache.get(patientId);
  if (cached) {
    return cached;
  }
  try {
    const data = await httpListPatientAllergyHistory({ patientId, encounterId });
    const text = String(data?.summaryText ?? '').trim() || '未登记';
    cache.set(patientId, text);
    return text;
  } catch {
    return '未登记';
  }
}

export interface PrintInpatientPrintCenterOptions {
  docType: PrintDocType;
  patients: NurseStationModulePatient[];
  selectedRows: PrintPendingRow[];
  copies?: number;
  dateFrom: string;
  dateTo: string;
  executionDeadline: string;
  /** 费用清单/明细单：与费用明细页「费用状态」一致；未传则待结算 */
  costStatusEnum?: NurseStationCostDetailStatusFilter;
  /** 费用清单/明细单：与费用明细页关键字一致；未传不过滤 */
  costKeyword?: string;
  /** 费用清单/明细单：与费用明细页类型筛选一致；未传不过滤 */
  costCategoryCodes?: string[];
  /** 费用清单/明细单：与费用明细页病案结算项筛选一致；未传不过滤（纸面仍不打该列） */
  costMrSettlementTypeCodes?: string[];
  /** 费用清单/明细单：与费用明细页「麻醉统计」一致；未传则不过滤 */
  anesthesiaStatisticsOnly?: boolean;
  /** 费用清单/明细单：与费用明细页「手术统计」一致；未传则不过滤 */
  surgeryStatisticsOnly?: boolean;
  /**
   * 长期/临时医嘱明细开立时间排序；病案/医生站传入时跟列表正倒序。
   * 不传默认正序（先开在上）；比较用瞬时值而非字符串。
   */
  orderOpenedTimeSort?: 'asc' | 'desc';
  /**
   * @deprecated 改传 orderOpenedTimeSort；true 仍等价 asc。
   */
  orderOpenedTimeAsc?: boolean;
  /**
   * 长/临医嘱取数：nurse_audited=护士已校对（打印中心）；doctor_advice=病案归档（医生站全量 + 已校对合并）。
   */
  orderPrintDataSource?: OrderPrintDataSource;
  /**
   * 输液巡视卡：是否按频次打印（默认 true）。
   * true：同一张卡按每日次数出纸（日两次打两张）；false：每患者一张。
   */
  splitByFrequency?: boolean;
  /** 临时医嘱：全部 / 手术 / 麻醉 / 嘱托 */
  tempOrderSurgeryAnesthFilter?: TempOrderSurgeryAnesthFilter;
  /**
   * 手麻工作站直打：不勾选待打行，按轨全量出纸（麻醉含已签发+已校对）。
   * 护士站打印中心勿传，保持勾选门控。
   */
  skipTempOrderSelection?: boolean;
  /** 手术站按行打印：收窄到单张手术申请（单号 / 术式 requestId） */
  tempOrderRowScope?: TempOrderPrintRowScope;
  /**
   * 汇总领药单取数：nurse_station=护士站 IF-IP-SUM-03（管辖病区门控）；
   * pharmacy=药房 IF-IPS-02（药房可见范围）。未传默认护士站。
   */
  dispenseSummaryDataSource?: 'nurse_station' | 'pharmacy';
  /**
   * 麻醉工作站发退药打印：IF-IP-SUM-03/09 手麻科室旁路，不依赖护士病区岗。
   */
  surgeryAnesthWorkstationScope?: boolean;
  /** 打印中心下拉指定的打印机；传入后不再弹选机框 */
  printer?: string;
  /** 批量进度（采血贴等逐张打） */
  onProgress?: (progress: PrintCenterProgress) => void;
  /** true：屏幕预览（hiprint getHtml），不直接送打 */
  preview?: boolean;
}

/** 打印中心场景 → 模板校正（用药单 rowspan / 采血贴 busNo 条码可扫） */
function resolvePrintCenterTransform(
  scenarioCode: string,
): ((printJson: Record<string, unknown>) => Record<string, unknown>) | undefined {
  if (scenarioCode === PRINT_SCENARIO.ipOralMedSheetPrint) {
    return normalizeOralMedSheetPrintJson;
  }
  if (
    scenarioCode === PRINT_SCENARIO.ipSpecimenBarcodePrint ||
    scenarioCode === PRINT_SCENARIO.opSpecimenBarcodePrint
  ) {
    return normalizeSpecimenBarcodePrintJson;
  }
  // 住院检查/检验单勿挂 normalizeServiceApplyPrintJson：
  // 该改写面向门诊申请单（把 diagnosisText.left 拽到 38），
  // 挂到住院模板会与科别(left=24)叠字。门诊场景见 print-service-apply.ts。
  return undefined;
}

export interface PrintCenterProgress {
  /** 已完成张数（含失败跳过） */
  current: number;
  /** 计划总张数 */
  total: number;
  /** 当前任务简述 */
  label?: string;
}

async function printOnce(options: {
  scenarioCode: string;
  source: unknown;
  copies?: number;
  jobName?: string;
  bizRef?: Record<string, unknown>;
  printer?: string;
  /** 批量静默：失败不弹排查框，由调用方汇总 */
  background?: boolean;
  /** true：屏幕预览，不直接送打 */
  preview?: boolean;
}): Promise<PrintResult> {
  const printer = options.printer?.trim();
  return print({
    scenarioCode: options.scenarioCode,
    source: options.source,
    copies: options.copies ?? 1,
    jobName: options.jobName ?? resolvePrintScenarioLabel(options.scenarioCode),
    bizRef: options.bizRef,
    transformPrintJson: resolvePrintCenterTransform(options.scenarioCode),
    printer,
    selectPrinter: printer ? 'never' : 'auto',
    background: options.background === true,
    preview: options.preview === true,
  });
}

/** 批量贴签间隔，减轻老机器 / 共享队列连打压力 */
function delayPrintMs(ms: number): Promise<void> {
  return new Promise((resolve) => window.setTimeout(resolve, ms));
}

/** 住院护士站打印中心：按单据拉取业务数据后走 print() */
export async function printInpatientPrintCenter(
  options: PrintInpatientPrintCenterOptions,
): Promise<{ ok: boolean; count: number }> {
  const {
    docType,
    patients,
    selectedRows,
    copies = 1,
    dateFrom,
    dateTo,
    executionDeadline,
    costStatusEnum = 'PENDING_SETTLEMENT',
    costKeyword,
    costCategoryCodes,
    costMrSettlementTypeCodes,
    anesthesiaStatisticsOnly = false,
    surgeryStatisticsOnly = false,
    orderOpenedTimeAsc,
    orderOpenedTimeSort,
    orderPrintDataSource = 'nurse_audited',
    splitByFrequency = true,
    tempOrderSurgeryAnesthFilter = 'all',
    skipTempOrderSelection = false,
    tempOrderRowScope,
    dispenseSummaryDataSource = 'nurse_station',
    surgeryAnesthWorkstationScope = false,
  } = options;
  const printer = String(options.printer ?? '').trim() || undefined;
  const onProgress = options.onProgress;
  const preview = options.preview === true;
  const rows = selectedRows;
  // 长/临医嘱单默认开立正序；病案/医生站显式传入 orderOpenedTimeSort 时跟列表
  const resolvedOrderOpenedTimeSort: 'asc' | 'desc' =
    orderOpenedTimeSort ?? (orderOpenedTimeAsc === true ? 'asc' : 'asc');

  if (docType === 'temp_sheet') {
    ElMessage.warning('体温单打印模板尚未制作，暂不可打印');
    return { ok: false, count: 0 };
  }

  if (!PRINT_CENTER_WIRED_DOC_TYPES.includes(docType)) {
    ElMessage.warning('未知打印单据');
    return { ok: false, count: 0 };
  }

  // 病案归档长/临嘱、手麻工作站直打（行内/右下角）：可不勾待打行
  const surgeryAnesthWorkstationTempPrint =
    docType === 'temp_order' &&
    (skipTempOrderSelection === true ||
      tempOrderSurgeryAnesthFilter === 'surgery' ||
      tempOrderSurgeryAnesthFilter === 'anesthesia' ||
      Boolean(tempOrderRowScope));
  const allowEmptySelection =
    (orderPrintDataSource === 'doctor_advice' &&
      (docType === 'long_order' || docType === 'temp_order')) ||
    surgeryAnesthWorkstationTempPrint;
  if (rows.length <= 0 && !allowEmptySelection) {
    ElMessage.warning('请先勾选待打条目');
    return { ok: false, count: 0 };
  }

  try {
    if (docType === 'infusion_label') {
      let printedCount = 0;
      const fallbackDay = dateFrom || dateTo || dayjs().format('YYYY-MM-DD');
      for (const row of rows) {
        const patient = resolvePatient(patients, row);
        const encounterId = String(patient?.id || row.encounterId || '').trim();
        const groupKey = String(row.groupId || row.orderId || '').trim();
        // 跨天待打行自带 queryDate；否则从 listRowKey 末段或区间起日回落
        const rowDay = resolveInfusionPendingQueryDate(row, fallbackDay);
        const listRowKey =
          String(row.listRowKey ?? '').trim() ||
          buildInfusionPrintListRowKey(encounterId, groupKey, rowDay);
        const source = await buildInfusionPrintSource(patients, row, rowDay);
        const result = await printInfusionLabel({
          encounterId: encounterId || row.id,
          source,
          jobName: `输液贴·${row.bedNo}${row.patientName}`,
          scenarioCode: PRINT_SCENARIO.ipInfusionLabelPrint,
          printer,
          bizRefExtra: {
            queryDate: rowDay,
            listRowKeys: listRowKey ? [listRowKey] : [],
            encounterIds: encounterId ? [encounterId] : [],
          },
        });
        if (result.ok) {
          printedCount += result.count;
        }
      }
      return { ok: printedCount > 0, count: printedCount };
    }

    if (docType === 'patrol_card') {
      let printedCount = 0;
      // 按就诊成卡：勾选组打在同一张巡视卡上，不是一组一张
      for (const encounterRows of groupPatrolRowsByEncounter(rows).values()) {
        const head = encounterRows[0];
        if (!head) {
          continue;
        }
        const encounterId = strBiz(head.encounterId);
        const patient = resolvePatient(patients, head);
        const groupKeys = collectPatrolGroupKeys(encounterRows);
        if (groupKeys.length <= 0) {
          continue;
        }
        const source = await buildPatrolCardPrintSource(
          patients,
          head,
          executionDeadline,
          groupKeys,
        );
        const timesPerDay = splitByFrequency
          ? await resolvePatrolEncounterTimesPerDay(encounterRows)
          : 1;
        const listRowKeys = collectListRowKeys(encounterRows);
        // 按每日次数出纸（日两次打两张同一张卡）
        for (let timeIndex = 0; timeIndex < timesPerDay; timeIndex += 1) {
          const suffix = timesPerDay > 1 ? ` (第${timeIndex + 1}/${timesPerDay}次)` : '';
          const result = await printOnce({
            printer,
            scenarioCode: PRINT_SCENARIO.ipPatrolCardPrint,
            source,
            copies,
            jobName: `输液巡视卡·${head.bedNo}${head.patientName}${suffix}`,
            bizRef: {
              scenarioCode: PRINT_SCENARIO.ipPatrolCardPrint,
              encounterId: patient?.id ?? encounterId,
              encounterIds: [strBiz(patient?.id ?? encounterId)].filter(Boolean),
              listRowKeys,
              queryDate: resolveQueryDate(dateFrom, dateTo),
              timeIndex: timeIndex + 1,
              timesPerDay,
            },
          });
          if (result.ok) {
            printedCount += 1;
          }
        }
      }
      if (printedCount <= 0) {
        ElMessage.warning('没有可打印的输液巡视卡（需有输液药品）');
      }
      return { ok: printedCount > 0, count: printedCount };
    }

    if (docType === 'wristband') {
      let printedCount = 0;
      const allergyTextByPatientId = new Map<string, string>();
      for (const row of rows) {
        const patient = resolvePatient(patients, row);
        const allergyText = await loadWristbandAllergyText(patient, allergyTextByPatientId);
        const result = await printOnce({
            printer,
          scenarioCode: PRINT_SCENARIO.ipWristbandPrint,
          source: buildWristbandPrintSource(patients, row, allergyText),
          copies,
          jobName: `腕带·${row.bedNo}${row.patientName}`,
          bizRef: {
            scenarioCode: PRINT_SCENARIO.ipWristbandPrint,
            encounterId: patient?.id ?? row.encounterId,
            encounterIds: [String(patient?.id ?? row.encounterId ?? '').trim()].filter(Boolean),
          },
        });
        if (result.ok) {
          printedCount += 1;
        }
      }
      return { ok: printedCount > 0, count: printedCount };
    }

    if (docType === 'bed_card') {
      let printedCount = 0;
      for (const row of rows) {
        const patient = resolvePatient(patients, row);
        const result = await printOnce({
            printer,
          scenarioCode: PRINT_SCENARIO.ipBedCardPrint,
          source: buildBedCardPrintSource(patients, row),
          copies,
          jobName: `床头卡·${row.bedNo}${row.patientName}`,
          bizRef: {
            scenarioCode: PRINT_SCENARIO.ipBedCardPrint,
            encounterId: patient?.id ?? row.encounterId,
            encounterIds: [String(patient?.id ?? row.encounterId ?? '').trim()].filter(Boolean),
          },
        });
        if (result.ok) {
          printedCount += 1;
        }
      }
      return { ok: printedCount > 0, count: printedCount };
    }

    if (docType === 'oral_med_label') {
      let printedCount = 0;
      const fromDay = dateFrom || dateTo || dayjs().format('YYYY-MM-DD');
      const toDay = dateTo || fromDay;
      for (const row of rows) {
        const patient = resolvePatient(patients, row);
        const source = await buildOralMedLabelPrintSource(patients, row, fromDay, toDay);
        const listRowKey = String(row.listRowKey || row.orderId || row.id || '').trim();
        const result = await printOnce({
            printer,
          scenarioCode: PRINT_SCENARIO.ipOralMedLabelPrint,
          source,
          copies,
          jobName: `口服药贴·${row.bedNo}${row.patientName}`,
          bizRef: {
            scenarioCode: PRINT_SCENARIO.ipOralMedLabelPrint,
            encounterId: patient?.id ?? row.encounterId,
            orderId: row.orderId,
            listRowKey,
            listRowKeys: listRowKey ? [listRowKey] : [],
            queryDate: fromDay,
            dateFrom: fromDay,
            dateTo: toDay,
          },
        });
        if (result.ok) {
          printedCount += 1;
        }
      }
      return { ok: printedCount > 0, count: printedCount };
    }

    const serviceApplyJob = resolveServiceApplyPrintJob(docType);
    if (serviceApplyJob) {
      const sources = await buildServiceApplyPrintSources(
        patients,
        rows,
        executionDeadline,
        serviceApplyJob.kind,
        dateFrom,
        dateTo,
      );
      if (sources.length <= 0) {
        ElMessage.warning(`没有可打印的${serviceApplyJob.jobPrefix}`);
        return { ok: false, count: 0 };
      }
      let printedCount = 0;
      for (const item of sources) {
        const serviceRequestIds = collectOrderIds(
          rows.filter((row) => strBiz(row.encounterId) === strBiz(item.encounterId)),
        );
        const result = await printOnce({
          printer,
          scenarioCode: serviceApplyJob.scenarioCode,
          source: item.source,
          copies,
          jobName: `${serviceApplyJob.jobPrefix}·${item.bedNo}${item.patientName}`,
          bizRef: {
            scenarioCode: serviceApplyJob.scenarioCode,
            encounterId: item.encounterId,
            serviceRequestIds,
            kind: serviceApplyJob.kind,
          },
        });
        if (result.ok) {
          printedCount += 1;
        }
      }
      return { ok: printedCount > 0, count: printedCount };
    }

    // 采血贴：合管一组一张（组内项目名拼接）；无合管逐条。一次发完全部组，bizRef 带组内全部 SR。
    if (docType === 'specimen_barcode') {
      const selectedItemCount = rows.filter((row) => {
        const orderId = String(row.orderId ?? '').trim();
        if (!orderId) {
          return false;
        }
        return !isBloodCollectionFeePrintItem(String(row.catalogBusNo ?? '').trim());
      }).length;
      const groupedTargets = groupPrintPendingSpecimenBarcodeRows(rows);
      const jobs: Array<{
        encounterId: string;
        serviceRequestId: string;
        memberServiceRequestIds: string[];
        bedNo: string;
        patientName: string;
        genderEnumText: string;
        ageText: string;
        itemName: string;
        barcode: string;
        priorityEnum?: string;
        tubeColorText?: string;
      }> = [];
      for (const target of groupedTargets) {
        const anchorRow =
          rows.find((row) => String(row.orderId ?? '').trim() === target.serviceRequestId) ??
          rows.find((row) => String(row.encounterId ?? '').trim() === target.encounterId);
        const patient = anchorRow ? resolvePatient(patients, anchorRow) : undefined;
        const encounterId = String(
          target.encounterId ?? patient?.id ?? anchorRow?.encounterId ?? '',
        ).trim();
        const serviceRequestId = String(target.serviceRequestId ?? '').trim();
        if (!encounterId || !serviceRequestId) {
          continue;
        }
        const memberServiceRequestIds = (
          target.memberServiceRequestIds?.length
            ? target.memberServiceRequestIds
            : [serviceRequestId]
        )
          .map((id) => String(id ?? '').trim())
          .filter(Boolean);
        const labelCopies =
          resolveSpecimenBarcodeLabelCount(target.labelCount) * Math.max(1, copies);
        const bedNo = String(patient?.bedNo ?? target.bedNo ?? '').trim();
        const patientName = String(patient?.name ?? target.patientName ?? '').trim();
        const jobBase = {
          encounterId,
          serviceRequestId,
          memberServiceRequestIds,
          bedNo,
          patientName,
          genderEnumText: String(patient?.gender ?? '').trim(),
          ageText: patient?.age == null ? '' : `${patient.age}岁`,
          itemName: String(target.itemName ?? '').trim(),
          barcode: String(target.barcode ?? '').trim() || serviceRequestId,
          priorityEnum: String(target.priorityEnum ?? '').trim() || undefined,
          tubeColorText:
            String(target.tubeColorText ?? '').trim() ||
            String(anchorRow?.tubeColorText ?? '').trim() ||
            undefined,
        };
        for (let i = 0; i < labelCopies; i += 1) {
          jobs.push(jobBase);
        }
      }
      if (jobs.length <= 0) {
        ElMessage.warning('没有可打印的采血贴');
        return { ok: false, count: 0 };
      }

      let printedCount = 0;
      let failedCount = 0;
      const total = jobs.length;
      onProgress?.({ current: 0, total, label: '准备打印采血贴…' });
      for (let index = 0; index < jobs.length; index += 1) {
        const job = jobs[index]!;
        const label = `${job.bedNo}${job.patientName} · ${job.itemName || '采血贴'}`;
        onProgress?.({ current: index, total, label });
        try {
          const result = await printOnce({
            printer,
            scenarioCode: PRINT_SCENARIO.ipSpecimenBarcodePrint,
            source: {
              bedNo: job.bedNo,
              patientName: job.patientName,
              genderEnumText: job.genderEnumText,
              ageText: job.ageText,
              itemName: job.itemName,
              serviceRequestId: job.serviceRequestId,
              barcode: job.barcode,
              priorityEnum: job.priorityEnum,
              tubeColorText: job.tubeColorText,
            },
            copies: 1,
            background: true,
            jobName: `采血贴·${job.bedNo}${job.patientName} (${index + 1}/${total})`,
            bizRef: {
              scenarioCode: PRINT_SCENARIO.ipSpecimenBarcodePrint,
              encounterId: job.encounterId,
              serviceRequestId: job.serviceRequestId,
              // 合管组内全部 SR，一次点打印后组内行全部记已打
              serviceRequestIds: job.memberServiceRequestIds,
            },
          });
          if (result.ok) {
            printedCount += 1;
          } else {
            failedCount += 1;
          }
        } catch {
          failedCount += 1;
        }
        onProgress?.({ current: index + 1, total, label });
        // 张与张之间稍歇，避免老机 / 共享队列连打中断
        if (index + 1 < jobs.length) {
          await delayPrintMs(280);
        }
      }
      onProgress?.({ current: total, total, label: '采血贴发送完毕' });
      if (printedCount <= 0) {
        ElMessage.warning(
          failedCount > 0
            ? `采血贴全部失败（${failedCount} 张），请检查打印机队列后重试`
            : '没有可打印的采血贴',
        );
        return { ok: false, count: 0 };
      }
      const mergeHint =
        selectedItemCount > total
          ? `（勾选 ${selectedItemCount} 项，合管后 ${total} 张）`
          : '';
      if (failedCount > 0) {
        ElMessage.warning(
          `采血贴已发送 ${printedCount}/${total} 张${mergeHint}，失败 ${failedCount} 张`,
        );
      } else {
        ElMessage.success(`采血贴已发送 ${printedCount} 张${mergeHint}`);
      }
      return { ok: true, count: printedCount };
    }

    if (docType === 'nursing_record') {
      const source = await buildNursingRecordPrintSource(patients, dateFrom, dateTo);
      const result = await printOnce({
            printer,
        scenarioCode: PRINT_SCENARIO.ipNursingRecordPrint,
        source,
        copies,
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipNursingRecordPrint,
          encounterId: patients[0]?.id,
          encounterIds: [String(patients[0]?.id ?? '').trim()].filter(Boolean),
          dateFrom,
          dateTo,
        },
      });
      return { ok: result.ok, count: result.ok ? 1 : 0 };
    }

    if (docType === 'fee_list') {
      const source = await buildFeeListPrintSource(
        patients,
        dateFrom,
        dateTo,
        costStatusEnum,
        anesthesiaStatisticsOnly === true,
        surgeryStatisticsOnly === true,
        {
          keyword: costKeyword,
          categoryCodes: costCategoryCodes,
          mrSettlementTypeCodes: costMrSettlementTypeCodes,
        },
      );
      if ((source.feeRows ?? []).length <= 0) {
        ElMessage.warning('没有可打印的费用清单');
        return { ok: false, count: 0 };
      }
      const result = await printOnce({
        printer,
        preview,
        scenarioCode: PRINT_SCENARIO.ipFeeListPrint,
        source,
        copies,
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipFeeListPrint,
          encounterId: patients[0]?.id,
          encounterIds: [String(patients[0]?.id ?? '').trim()].filter(Boolean),
          dateFrom,
          dateTo,
        },
      });
      return { ok: result.ok, count: result.ok ? 1 : 0 };
    }

    if (docType === 'fee_detail') {
      const source = await buildFeeDetailPrintSource(
        patients,
        dateFrom,
        dateTo,
        costStatusEnum,
        anesthesiaStatisticsOnly === true,
        surgeryStatisticsOnly === true,
        {
          keyword: costKeyword,
          categoryCodes: costCategoryCodes,
          mrSettlementTypeCodes: costMrSettlementTypeCodes,
        },
      );
      if ((source.feeRows ?? []).length <= 0) {
        ElMessage.warning('没有可打印的费用明细');
        return { ok: false, count: 0 };
      }
      const result = await printOnce({
        printer,
        preview,
        scenarioCode: PRINT_SCENARIO.ipFeeDetailPrint,
        source,
        copies,
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipFeeDetailPrint,
          encounterId: patients[0]?.id,
          encounterIds: [String(patients[0]?.id ?? '').trim()].filter(Boolean),
          dateFrom,
          dateTo,
        },
      });
      return { ok: result.ok, count: result.ok ? 1 : 0 };
    }

    if (docType === 'temp_order') {
      const surgeryOnly = tempOrderSurgeryAnesthFilter === 'surgery';
      const anesthesiaOnly = tempOrderSurgeryAnesthFilter === 'anesthesia';
      let applyScope: 'anesthesia' | 'default' | 'surgery' = 'default';
      if (surgeryOnly) {
        applyScope = 'surgery';
      } else if (anesthesiaOnly) {
        applyScope = 'anesthesia';
      }
      const source = await buildTempOrderPrintSource(
        patients,
        rows,
        executionDeadline,
        dateFrom,
        dateTo,
        resolvedOrderOpenedTimeSort,
        orderPrintDataSource,
        applyScope,
        tempOrderRowScope,
      );
      if (source.orderRows.length <= 0) {
        if (surgeryOnly) {
          ElMessage.warning('没有可打印的手术医嘱');
        } else if (anesthesiaOnly) {
          ElMessage.warning('没有可打印的麻醉医嘱（需已签发，含已校对）');
        } else {
          ElMessage.warning('没有可打印的临时医嘱');
        }
        return { ok: false, count: 0 };
      }
      let jobName: string | undefined;
      let therapyTypeBiz: string = 'temp';
      if (surgeryOnly) {
        jobName = '手术医嘱';
        therapyTypeBiz = 'surgery';
      } else if (anesthesiaOnly) {
        jobName = '麻醉医嘱';
        therapyTypeBiz = 'anesthesia';
      }
      const encounterIdsForBiz =
        collectEncounterIds(rows).length > 0
          ? collectEncounterIds(rows)
          : patients.map((p) => String(p.id ?? '').trim()).filter(Boolean);
      const result = await printOnce({
        printer,
        preview,
        scenarioCode: PRINT_SCENARIO.ipTempOrderPrint,
        source,
        copies,
        jobName,
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipTempOrderPrint,
          encounterIds: encounterIdsForBiz,
          listRowKeys: collectListRowKeys(rows),
          dateFrom,
          dateTo,
          therapyType: therapyTypeBiz,
        },
      });
      return { ok: result.ok, count: result.ok ? 1 : 0 };
    }

    if (docType === 'long_order') {
      const source = await buildLongOrderPrintSource(
        patients,
        rows,
        executionDeadline,
        dateFrom,
        dateTo,
        resolvedOrderOpenedTimeSort,
        orderPrintDataSource,
      );
      if (source.orderRows.length <= 0) {
        ElMessage.warning('没有可打印的长期医嘱');
        return { ok: false, count: 0 };
      }
      const result = await printOnce({
            printer,
        scenarioCode: PRINT_SCENARIO.ipLongOrderPrint,
        source,
        copies,
        jobName: '长期医嘱',
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipLongOrderPrint,
          encounterIds: collectEncounterIds(rows),
          listRowKeys: collectListRowKeys(rows),
          therapyType: 'long',
          dateFrom,
          dateTo,
        },
      });
      return { ok: result.ok, count: result.ok ? 1 : 0 };
    }

    if (docType === 'dispense_summary') {
      let okCount = 0;
      for (const row of rows) {
        const summaryNo = strSummaryNo(row);
        if (!summaryNo) {
          continue;
        }
        let source;
        if (dispenseSummaryDataSource === 'pharmacy') {
          source = await buildPharmacyDispenseSummaryPrintSource(summaryNo);
        } else {
          source = await buildDispenseSummaryPrintSource(summaryNo, {
            surgeryAnesthWorkstationScope,
          });
        }
        const result = await printOnce({
            printer,
          scenarioCode: PRINT_SCENARIO.ipDispenseSummaryPrint,
          source,
          copies,
          jobName: row.title,
          bizRef: {
            scenarioCode: PRINT_SCENARIO.ipDispenseSummaryPrint,
            summaryNo,
            summaryNos: [summaryNo],
          },
        });
        if (result.ok) {
          okCount += 1;
        }
      }
      return { ok: okCount > 0, count: okCount };
    }

    if (docType === 'dispense_sheet') {
      let okCount = 0;
      for (const row of rows) {
        const summaryNo = strSummaryNo(row);
        if (!summaryNo) {
          continue;
        }
        const source = await buildDispenseSheetPrintSource(summaryNo, {
          surgeryAnesthWorkstationScope,
        });
        const result = await printOnce({
            printer,
          scenarioCode: PRINT_SCENARIO.ipDispenseSheetPrint,
          source,
          copies,
          jobName: row.title,
          bizRef: {
            scenarioCode: PRINT_SCENARIO.ipDispenseSheetPrint,
            summaryNo,
            summaryNos: [summaryNo],
          },
        });
        if (result.ok) {
          okCount += 1;
        }
      }
      return { ok: okCount > 0, count: okCount };
    }

    if (docType === 'order_dispense_sheet') {
      // 一张连续多人：勾选药品按患者分块排在同一 PrintData（含口服）
      const fromDay = dateFrom || dateTo || dayjs().format('YYYY-MM-DD');
      const source = await buildOrderDispenseSheetPrintSource(patients, rows, fromDay);
      if ((source.patientBlocks ?? []).length <= 0) {
        ElMessage.warning('没有可打印的已执行药品');
        return { ok: false, count: 0 };
      }
      const listRowKeys = collectListRowKeys(rows);
      const encounterIds = collectEncounterIds(rows);
      const result = await printOnce({
            printer,
        scenarioCode: PRINT_SCENARIO.ipOrderDispenseSheetPrint,
        source,
        copies,
        jobName: `摆药单·${fromDay}`,
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipOrderDispenseSheetPrint,
          queryDate: fromDay,
          listRowKeys,
          encounterIds,
        },
      });
      return { ok: result.ok, count: result.ok ? 1 : 0 };
    }

    if (docType === 'oral_med_sheet') {
      // 默认一张连续多人；院点按患者 / 每张中药方各打一张，字段对齐库模板
      const fromDay = dateFrom || dateTo || dayjs().format('YYYY-MM-DD');
      const source = await buildOralMedSheetPrintSource(patients, rows, fromDay);
      const blocks = source.patientBlocks ?? [];
      if (blocks.length <= 0) {
        ElMessage.warning('没有可打印的已执行药品');
        return { ok: false, count: 0 };
      }
      const listRowKeys = collectListRowKeys(rows);
      const encounterIds = collectEncounterIds(rows);
      if (ORAL_MED_SHEET_SPLIT_TCM_SHEETS === true) {
        let printedCount = 0;
        for (const block of blocks) {
          const result = await printOnce({
            printer,
            scenarioCode: PRINT_SCENARIO.ipOralMedSheetPrint,
            source: {
              hospitalName: source.hospitalName,
              documentTitle: source.documentTitle,
              executeDateText: source.executeDateText,
              patientHeadText: block.patientHeadText,
              patientSignLabel: block.patientSignLabel,
              drugRows: block.drugRows,
              patientBlocks: [block],
            },
            copies,
            jobName: `患者用药单·${fromDay}`,
            bizRef: {
              scenarioCode: PRINT_SCENARIO.ipOralMedSheetPrint,
              queryDate: fromDay,
              listRowKeys,
              encounterIds,
            },
          });
          if (result.ok) {
            printedCount += 1;
          }
        }
        return { ok: printedCount > 0, count: printedCount };
      }
      const result = await printOnce({
            printer,
        scenarioCode: PRINT_SCENARIO.ipOralMedSheetPrint,
        source,
        copies,
        jobName: `患者用药单·${fromDay}`,
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipOralMedSheetPrint,
          queryDate: fromDay,
          listRowKeys,
          encounterIds,
        },
      });
      return { ok: result.ok, count: result.ok ? 1 : 0 };
    }
  } catch (error) {
    const message = error instanceof Error ? error.message : '打印数据准备失败';
    ElMessage.error(message);
    return { ok: false, count: 0 };
  }

  return { ok: false, count: 0 };
}

function strSummaryNo(row: PrintPendingRow): string {
  return String(row.summaryNo ?? '').trim();
}

function strBiz(value: unknown): string {
  return String(value ?? '').trim();
}

/** 合打审计：收集稳定 listRowKey */
function collectListRowKeys(rows: PrintPendingRow[]): string[] {
  return rows.map((row) => strBiz(row.listRowKey)).filter((key) => key.length > 0);
}

function collectEncounterIds(rows: PrintPendingRow[]): string[] {
  return [...new Set(rows.map((row) => strBiz(row.encounterId)).filter((id) => id.length > 0))];
}

/** 检查/检验：orderId 即 serviceRequestId */
function collectOrderIds(rows: PrintPendingRow[]): string[] {
  return [...new Set(rows.map((row) => strBiz(row.orderId)).filter((id) => id.length > 0))];
}

function resolveQueryDate(dateFrom: string, dateTo: string): string {
  return dateFrom || dateTo || dayjs().format('YYYY-MM-DD');
}

/** 输液贴待打行查询日：优先 row.queryDate，其次 listRowKey 末段 YYYY-MM-DD */
function resolveInfusionPendingQueryDate(row: PrintPendingRow, fallback: string): string {
  const fromField = strBiz(row.queryDate);
  if (/^\d{4}-\d{2}-\d{2}$/.test(fromField)) {
    return fromField;
  }
  const key = strBiz(row.listRowKey);
  const day = key.split('|').pop() ?? '';
  if (/^\d{4}-\d{2}-\d{2}$/.test(day)) {
    return day;
  }
  return fallback;
}

/** 巡视卡勾选行按就诊归并（同一患者合成一张卡） */
function groupPatrolRowsByEncounter(rows: PrintPendingRow[]): Map<string, PrintPendingRow[]> {
  const byEncounter = new Map<string, PrintPendingRow[]>();
  for (const row of rows) {
    const encounterId = strBiz(row.encounterId);
    if (!encounterId) {
      continue;
    }
    const existing = byEncounter.get(encounterId);
    if (!existing) {
      byEncounter.set(encounterId, [row]);
      continue;
    }
    existing.push(row);
  }
  return byEncounter;
}

/** 巡视卡勾选组键（与待打行 groupId 对齐） */
function collectPatrolGroupKeys(rows: PrintPendingRow[]): string[] {
  const keys: string[] = [];
  const seen = new Set<string>();
  for (const row of rows) {
    const key = strBiz(row.groupId) || strBiz(row.orderId);
    if (!key || seen.has(key)) {
      continue;
    }
    seen.add(key);
    keys.push(key);
  }
  return keys;
}

/** 巡视卡按就诊成卡后的每日张数：勾选组里取最大频次 */
async function resolvePatrolEncounterTimesPerDay(rows: PrintPendingRow[]): Promise<number> {
  let maxTimes = 1;
  for (const row of rows) {
    const times = await resolvePatrolPrintTimesPerDay(row);
    if (times > maxTimes) {
      maxTimes = times;
    }
  }
  return maxTimes;
}

/** 巡视卡每日次数：优先 rateCode（与输液贴同源），否则当日槽位 */
async function resolvePatrolPrintTimesPerDay(row: PrintPendingRow): Promise<number> {
  const rateCode = strBiz(row.rateCode);
  if (rateCode) {
    const times = await resolveInfusionLabelPrintTimesPerDay([
      { rateCode } as Parameters<typeof resolveInfusionLabelPrintTimesPerDay>[0][number],
    ]);
    if (times > 0) {
      return times;
    }
  }
  const slots = row.daySlotCount ?? 0;
  return slots > 0 ? slots : 1;
}
