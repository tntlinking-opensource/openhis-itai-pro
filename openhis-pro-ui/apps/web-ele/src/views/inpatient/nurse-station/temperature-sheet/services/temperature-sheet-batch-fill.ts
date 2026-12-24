import type { NurseStationModulePatient } from '../../components/nurse-station-module-patient.types';
import type {
  TemperatureSheetExtraRecordDraft,
  TemperatureSheetFillRowDraft,
} from './map-nurse-station-temperature-sheet';
import type { TemperatureSheetDailyFourReason } from './temperature-sheet-daily-four';

import type { SaveNurseStationTemperatureSheetAtRecordedTimeRequest } from '#/api/inpatient/nurse-station/inpatient-nurse-station-temperature-sheet.types';

import { httpGetNurseStationTemperatureSheetData } from '#/api/inpatient/nurse-station/inpatient-nurse-station-temperature-sheet.http';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

import {
  applyFillSlotsToDraft,
  clearTemperatureSheetPreviousDaySupplementFields,
  createEmptyExtraRecord,
  createEmptyFillRow,
  createEmptyFillRows,
  isTemperatureSheetAdmissionRecordDate,
  mapFillRowToSaveRequest,
  normalizeTemperatureSheetRecordTime,
  syncFillRowChartTimeSlot,
} from './map-nurse-station-temperature-sheet';
import {
  collectDailyFourHighTempDates,
  resolveDailyFourHighTempLookbackStartDate,
  resolveDailyFourStatus,
  resolveNearestDailyFourRecordTime,
  resolveTemperatureSheetPageIndexForRecordDate,
} from './temperature-sheet-daily-four';
import { applyDetailItemsToFillRow } from './temperature-sheet-detail-items';
import {
  syncSpecialEventShortcutFields,
  syncSpecialEventTimesOnSelectionChange,
} from './temperature-sheet-special-events';

/** 批量体温单窗口天数（与后端 7d 分页一致） */
const BATCH_TEMPERATURE_SHEET_WINDOW_DAYS = 7;

/** 并行加载患者体温回显时的并发上限 */
export const TEMPERATURE_SHEET_BATCH_LOAD_CONCURRENCY = 8;

/**
 * 按时间批量保存：前端自动拆批步长（对齐医嘱取消执行超 50 自动拆批口径）。
 * 一人在非 22 槽填体征且带补充记录时，会拆成 2 条 IF-IP-TMP-03 请求；
 * 「待保存 N 条」按患者计，请求条数可达约 2N，故超限时自动分批，禁止硬拦。
 */
export const TEMPERATURE_SHEET_BATCH_SAVE_LIMIT = 50;

/** 按时间批量录入：单行患者草稿 */
export interface TemperatureSheetBatchFillRowDraft {
  /** 入院时间（判断入院日是否隐藏前一日统计项） */
  admissionAt?: string;
  bedNo: string;
  /** 当日日四触发原因（入院后三天/术后三天/体温偏高后三天/一级护理） */
  dailyFourReasons: TemperatureSheetDailyFourReason[];
  dayRows: TemperatureSheetFillRowDraft[];
  encounterId: string;
  /** 补充记录（图表槽为 22 时随本条保存，否则另提 22:00） */
  extraRecord: TemperatureSheetExtraRecordDraft;
  gender: string;
  loadError?: string;
  name: string;
  /** 护理级别展示名 */
  nurseLevel?: string;
  patientId: string;
  slotRow: TemperatureSheetFillRowDraft;
}

export interface TemperatureSheetBatchLoadProgress {
  done: number;
  total: number;
}

/** 补充记录是否有待保存内容 */
export function hasTemperatureSheetExtraRecordContent(
  extraRecord: TemperatureSheetExtraRecordDraft,
): boolean {
  return Object.values(extraRecord).some((value) => value.trim().length > 0);
}

/** 自然排序床号 */
export function compareTemperatureSheetBatchBedNo(a: string, b: string): number {
  return a.trim().localeCompare(b.trim(), 'zh-CN', { numeric: true });
}

/** 当前时分 HH:mm（批量默认录入时间；优先落近日四时点） */
export function resolveDefaultBatchRecordTimeHm(): string {
  return resolveNearestDailyFourRecordTime(new Date());
}

/** 按实际时分从回显槽中取行；无精确匹配则建空行 */
function resolveFillRowByRecordTime(
  fillSlots: Parameters<typeof applyFillSlotsToDraft>[0],
  recordTime: string,
): TemperatureSheetFillRowDraft {
  const normalized = normalizeTemperatureSheetRecordTime(recordTime);
  const matchedSlot = (fillSlots ?? []).find(
    (slot) => normalizeTemperatureSheetRecordTime(slot.timeSlot) === normalized,
  );
  const row = createEmptyFillRow();
  row.recordTime = normalized;
  syncFillRowChartTimeSlot(row);
  if (!matchedSlot) {
    return row;
  }
  row.vitalSignId = matchedSlot.vitalSignId?.trim() || undefined;
  applyDetailItemsToFillRow(row, createEmptyExtraRecord(), matchedSlot.detailItems);
  return row;
}

/** 从当日回显中提取目标时分行与补充记录 */
export function resolveBatchSlotRowFromFillSlots(
  fillSlots: Parameters<typeof applyFillSlotsToDraft>[0],
  recordTime: string,
): {
  dayRows: TemperatureSheetFillRowDraft[];
  extraRecord: TemperatureSheetExtraRecordDraft;
  slotRow: TemperatureSheetFillRowDraft;
} {
  const draft = applyFillSlotsToDraft(fillSlots ?? []);
  return {
    dayRows: draft.rows,
    extraRecord: draft.extraRecord,
    slotRow: resolveFillRowByRecordTime(fillSlots ?? [], recordTime),
  };
}

/** 由护士站患者列表构造批量录入行骨架 */
export function buildEmptyBatchFillRow(
  patient: NurseStationModulePatient,
  recordTime: string,
  recordDate?: string,
): TemperatureSheetBatchFillRowDraft {
  const dayRows = createEmptyFillRows();
  const slotRow = createEmptyFillRow();
  slotRow.recordTime = normalizeTemperatureSheetRecordTime(recordTime);
  syncFillRowChartTimeSlot(slotRow);
  const nurseLevel = patient.nurseLevel?.trim() || undefined;
  const dailyFour = resolveDailyFourStatus({
    recordDate: (recordDate ?? '').trim(),
    admissionAt: patient.admissionAt,
    nurseLevel,
  });
  return {
    encounterId: preserveApiIdForRequest(patient.id) ?? '',
    patientId: preserveApiIdForRequest(patient.patientId ?? patient.id) ?? '',
    bedNo: patient.bedNo?.trim() || '-',
    name: patient.name?.trim() || '-',
    gender: patient.gender?.trim() || '',
    admissionAt: patient.admissionAt,
    nurseLevel,
    dailyFourReasons: dailyFour.reasons,
    dayRows,
    slotRow,
    extraRecord: createEmptyExtraRecord(),
  };
}

/** 限制并发执行异步任务 */
async function mapWithConcurrency<T, R>(
  items: T[],
  limit: number,
  mapper: (item: T, index: number) => Promise<R>,
  onProgress?: (progress: TemperatureSheetBatchLoadProgress) => void,
): Promise<R[]> {
  if (items.length === 0) {
    return [];
  }
  const results: R[] = new Array(items.length);
  let nextIndex = 0;
  let done = 0;

  async function worker(): Promise<void> {
    while (nextIndex < items.length) {
      const current = nextIndex;
      nextIndex += 1;
      const item = items[current];
      if (item === undefined) {
        continue;
      }
      results[current] = await mapper(item, current);
      done += 1;
      onProgress?.({ done, total: items.length });
    }
  }

  const workerCount = Math.min(limit, items.length);
  await Promise.all(Array.from({ length: workerCount }, () => worker()));
  return results;
}

/** 并行加载左侧列表患者在指定日期、时分的回显 */
export async function loadTemperatureSheetBatchFillRows(
  patients: NurseStationModulePatient[],
  recordDate: string,
  recordTime: string,
  onProgress?: (progress: TemperatureSheetBatchLoadProgress) => void,
): Promise<TemperatureSheetBatchFillRowDraft[]> {
  const normalizedTime = normalizeTemperatureSheetRecordTime(recordTime);
  const sortedPatients = [...patients].sort((a, b) =>
    compareTemperatureSheetBatchBedNo(a.bedNo, b.bedNo),
  );

  const rows = await mapWithConcurrency(
    sortedPatients,
    TEMPERATURE_SHEET_BATCH_LOAD_CONCURRENCY,
    async (patient) => {
      const encounterId = preserveApiIdForRequest(patient.id);
      const patientId = preserveApiIdForRequest(patient.patientId ?? patient.id);
      const nurseLevel = patient.nurseLevel?.trim() || undefined;
      if (!encounterId || !patientId) {
        return {
          ...buildEmptyBatchFillRow(patient, normalizedTime, recordDate),
          loadError: '患者标识无效',
        };
      }

      try {
        const pageIndex = resolveTemperatureSheetPageIndexForRecordDate(
          recordDate,
          patient.admissionAt,
          BATCH_TEMPERATURE_SHEET_WINDOW_DAYS,
        );
        const response = await httpGetNurseStationTemperatureSheetData({
          encounterId,
          patientId,
          windowRange: '7d',
          pageIndex,
          focusRecordDate: recordDate,
        });
        const { dayRows, extraRecord, slotRow } = resolveBatchSlotRowFromFillSlots(
          response.fillSlots ?? [],
          normalizedTime,
        );
        syncSpecialEventTimesOnSelectionChange(slotRow);
        syncSpecialEventShortcutFields(slotRow);
        // 入院日不回显前一日统计项
        const resolvedExtra = isTemperatureSheetAdmissionRecordDate(recordDate, patient.admissionAt)
          ? clearTemperatureSheetPreviousDaySupplementFields(extraRecord)
          : extraRecord;
        const hospitalizationDay =
          response.derivedMeta?.hospitalizationDaysByDate?.[recordDate] ?? null;
        const postoperativeDay =
          response.derivedMeta?.postoperativeDaysByDate?.[recordDate] ?? null;
        // 高热日四需回溯录入日前 3 天；跨页时补载上一页体温点
        let highTempDates = collectDailyFourHighTempDates({
          temperaturePoints: response.temperaturePoints,
          gridRows: response.gridRows,
        });
        const lookbackStart = resolveDailyFourHighTempLookbackStartDate(recordDate);
        const windowFrom = (response.pagination?.dateFrom ?? '').trim();
        if (pageIndex > 0 && windowFrom && lookbackStart && lookbackStart < windowFrom) {
          try {
            const prevResponse = await httpGetNurseStationTemperatureSheetData({
              encounterId,
              patientId,
              windowRange: '7d',
              pageIndex: pageIndex - 1,
            });
            highTempDates = [
              ...new Set([
                ...highTempDates,
                ...collectDailyFourHighTempDates({
                  temperaturePoints: prevResponse.temperaturePoints,
                  gridRows: prevResponse.gridRows,
                }),
              ]),
            ].sort();
          } catch {
            // 上一页补载失败不影响主回显；高热日四可能漏判
          }
        }
        const dailyFour = resolveDailyFourStatus({
          recordDate,
          admissionAt: patient.admissionAt,
          hospitalizationDay,
          postoperativeDay,
          nurseLevel,
          highTempDates,
        });
        return {
          encounterId,
          patientId,
          bedNo: patient.bedNo?.trim() || '-',
          name: patient.name?.trim() || '-',
          gender: patient.gender?.trim() || '',
          admissionAt: patient.admissionAt,
          nurseLevel,
          dailyFourReasons: dailyFour.reasons,
          dayRows,
          slotRow,
          extraRecord: resolvedExtra,
        };
      } catch {
        return {
          ...buildEmptyBatchFillRow(patient, normalizedTime, recordDate),
          encounterId,
          patientId,
          loadError: '加载失败',
        };
      }
    },
    onProgress,
  );

  // 日四患者靠前，其余仍按床号
  return [...rows].sort((a, b) => {
    const aDaily = a.dailyFourReasons.length > 0 ? 0 : 1;
    const bDaily = b.dailyFourReasons.length > 0 ? 0 : 1;
    if (aDaily !== bDaily) {
      return aDaily - bDaily;
    }
    return compareTemperatureSheetBatchBedNo(a.bedNo, b.bedNo);
  });
}

/** 判断批量行是否有待保存内容（体征或补充记录） */
export function hasBatchFillRowSaveContent(row: TemperatureSheetBatchFillRowDraft): boolean {
  if (
    mapFillRowToSaveRequest(row.slotRow, row.extraRecord, '', row.encounterId, row.patientId) !==
    null
  ) {
    return true;
  }
  return hasTemperatureSheetExtraRecordContent(row.extraRecord);
}

/** 解析图表 22 槽草稿（非 22 槽时单独提交补充记录） */
function resolveBatchSlot22Row(
  row: TemperatureSheetBatchFillRowDraft,
): TemperatureSheetFillRowDraft {
  const found = row.dayRows.find((item) => item.timeSlot === '22');
  if (found) {
    return found;
  }
  return createEmptyFillRow('22');
}

/** 收集批量保存请求（补充记录挂图表 22 槽） */
export function collectBatchTemperatureSheetSaveRequests(
  rows: TemperatureSheetBatchFillRowDraft[],
  recordDate: string,
): SaveNurseStationTemperatureSheetAtRecordedTimeRequest[] {
  const requests: SaveNurseStationTemperatureSheetAtRecordedTimeRequest[] = [];
  const requestKeys = new Set<string>();

  /** 追加去重后的保存请求 */
  function pushRequest(
    request: SaveNurseStationTemperatureSheetAtRecordedTimeRequest | null,
  ): void {
    if (!request) {
      return;
    }
    const key = `${request.encounterId}|${request.timeSlot}`;
    if (requestKeys.has(key)) {
      return;
    }
    requestKeys.add(key);
    requests.push(request);
  }

  for (const row of rows) {
    // 入院日不提交前一日统计项
    const extraForSave = isTemperatureSheetAdmissionRecordDate(recordDate, row.admissionAt)
      ? clearTemperatureSheetPreviousDaySupplementFields(row.extraRecord)
      : row.extraRecord;
    // 当前时分落入图表 22 槽时带补充项，其它时次仅体征
    const slotExtra = row.slotRow.timeSlot === '22' ? extraForSave : createEmptyExtraRecord();
    pushRequest(
      mapFillRowToSaveRequest(row.slotRow, slotExtra, recordDate, row.encounterId, row.patientId),
    );

    // 非 22 槽但填了补充项：额外提交 22:00（保留当日已有 22 点体征）
    if (row.slotRow.timeSlot !== '22' && hasTemperatureSheetExtraRecordContent(extraForSave)) {
      pushRequest(
        mapFillRowToSaveRequest(
          resolveBatchSlot22Row(row),
          extraForSave,
          recordDate,
          row.encounterId,
          row.patientId,
        ),
      );
    }
  }
  return requests;
}

/** 批量保存结果摘要 */
export interface TemperatureSheetBatchSaveResult {
  failedPatients: Array<{ bedNo: string; message: string; name: string }>;
  savedCount: number;
}

/** 超限自动拆批时的进度（与医嘱取消执行超 50 拆批进度语义一致） */
export interface TemperatureSheetBatchSaveProgress {
  /** 当前批序号，从 0 起 */
  batchIndex: number;
  /** 本批请求条数 */
  chunkSize: number;
  /** 本批内已提交条数 */
  doneInChunk: number;
  /** 全局已提交请求条数 */
  doneRequests: number;
  /** 总批次数 */
  totalBatches: number;
  /** 总请求条数（含补充记录拆出的 22:00） */
  totalRequests: number;
}

/**
 * 逐条提交批量保存请求；超过 {@link TEMPERATURE_SHEET_BATCH_SAVE_LIMIT} 时按批推进并回调进度。
 * 同一患者在非 22 槽录入时，可能拆成「当前时点体征 + 22:00 补充记录」两条请求；
 * savedCount 按患者去重，不按请求条数。禁止因超限截断未提交请求。
 *
 * @param requests 待提交的 IF-IP-TMP-03 请求列表
 * @param rowByEncounterId 就诊 id → 批量行（回写 vitalSignId、失败名单）
 * @param saveFn 单槽保存 HTTP
 * @param onProgress 超限拆批时的进度回调；≤上限可不传
 */
export async function saveTemperatureSheetBatchFillRows(
  requests: SaveNurseStationTemperatureSheetAtRecordedTimeRequest[],
  rowByEncounterId: Map<string, TemperatureSheetBatchFillRowDraft>,
  saveFn: (
    request: SaveNurseStationTemperatureSheetAtRecordedTimeRequest,
  ) => Promise<{ vitalSignId?: null | string }>,
  onProgress?: (progress: TemperatureSheetBatchSaveProgress) => void,
): Promise<TemperatureSheetBatchSaveResult> {
  const failedPatients: Array<{ bedNo: string; message: string; name: string }> = [];
  const savedEncounterIds = new Set<string>();
  const failedEncounterIds = new Set<string>();
  const totalRequests = requests.length;
  const totalBatches = Math.max(
    1,
    Math.ceil(totalRequests / TEMPERATURE_SHEET_BATCH_SAVE_LIMIT),
  );
  let doneRequests = 0;

  for (let offset = 0; offset < requests.length; offset += TEMPERATURE_SHEET_BATCH_SAVE_LIMIT) {
    const chunk = requests.slice(offset, offset + TEMPERATURE_SHEET_BATCH_SAVE_LIMIT);
    const batchIndex = Math.floor(offset / TEMPERATURE_SHEET_BATCH_SAVE_LIMIT);
    let doneInChunk = 0;
    // 每批开始时先推进度，便于工具栏展示「第 x/y 批」
    if (onProgress) {
      onProgress({
        batchIndex,
        totalBatches,
        doneRequests,
        totalRequests,
        chunkSize: chunk.length,
        doneInChunk,
      });
    }

    for (const request of chunk) {
      try {
        const response = await saveFn(request);
        // 同一患者可能有时点体征 + 22 点补充记录两条请求，提示按患者人数计
        savedEncounterIds.add(request.encounterId);
        const row = rowByEncounterId.get(request.encounterId);
        if (row && response.vitalSignId && request.timeSlot === row.slotRow.recordTime) {
          row.slotRow.vitalSignId = response.vitalSignId.trim() || undefined;
        }
      } catch (error) {
        // 同一患者后续请求失败不再重复入失败名单
        if (!failedEncounterIds.has(request.encounterId)) {
          failedEncounterIds.add(request.encounterId);
          const row = rowByEncounterId.get(request.encounterId);
          failedPatients.push({
            bedNo: row?.bedNo ?? '-',
            name: row?.name ?? '-',
            message: error instanceof Error ? error.message : '保存失败',
          });
        }
      }
      doneRequests += 1;
      doneInChunk += 1;
      if (onProgress) {
        onProgress({
          batchIndex,
          totalBatches,
          doneRequests,
          totalRequests,
          chunkSize: chunk.length,
          doneInChunk,
        });
      }
    }
  }

  return { savedCount: savedEncounterIds.size, failedPatients };
}

/** 判断行是否已有服务端回显（用于表格高亮） */
export function isBatchFillRowPersisted(row: TemperatureSheetBatchFillRowDraft): boolean {
  return Boolean(row.slotRow.vitalSignId?.trim());
}
