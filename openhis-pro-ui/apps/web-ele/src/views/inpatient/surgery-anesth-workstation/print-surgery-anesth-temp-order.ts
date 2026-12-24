/**
 * 手麻工作站临时医嘱单（手术轨 / 麻醉轨分轨，禁止串单）。
 * 手术站行内打印默认先预览，用户在预览窗确认后再送打。
 */
import type { NurseStationModulePatient } from '#/views/inpatient/nurse-station/components/nurse-station-module-patient.types';

import dayjs from 'dayjs';
import { ElMessage } from 'element-plus';

import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { printInpatientPrintCenter } from '#/views/inpatient/nurse-station/print-center/print-center-print';

/** 手术站按行打印入参 */
export interface PrintSurgeryTempOrderOptions {
  patient: NurseStationModulePatient;
  /** 手术申请单号；与 requestId 任一有值即按行收窄 */
  prescriptionNo?: string;
  /** 术式 requestId；仅该术式本体 */
  requestId?: string;
  /**
   * true=先屏幕预览再确认打印（手术站默认）；false=静默直打。
   * 未传时按预览处理。
   */
  preview?: boolean;
}

/** 麻醉站右下角打印入参 */
export interface PrintAnesthesiaTempOrderOptions {
  patient: NurseStationModulePatient;
}

/**
 * 手术临时医嘱单：取数与手术执行页同口径（surgeryApplyOnly + surgeryWorkstationList），
 * 仅手术本体、不带术前嘱托；再按行收窄到单张手术申请；默认先预览再送打。
 *
 * @param options 患者 + 可选单行范围
 */
export async function printSurgeryTempOrder(
  options: PrintSurgeryTempOrderOptions,
): Promise<{ ok: boolean; count: number }> {
  const patient = options.patient;
  const encounterId = preserveApiIdForRequest(patient.id);
  if (!encounterId) {
    ElMessage.warning('患者就诊信息不完整，无法打印');
    return { ok: false, count: 0 };
  }
  const prescriptionNo = String(options.prescriptionNo ?? '').trim();
  const requestId = preserveApiIdForRequest(options.requestId) ?? '';
  // 手术站：默认预览；仅显式 preview=false 时静默直打
  const preview = options.preview !== false;
  // 与页面 listNurseStationOrderExecute 同口径，禁止 doctor_advice 全量临嘱
  const result = await printInpatientPrintCenter({
    docType: 'temp_order',
    patients: [patient],
    selectedRows: [],
    dateFrom: '',
    dateTo: '',
    executionDeadline: dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss'),
    orderPrintDataSource: 'surgery_workstation',
    tempOrderSurgeryAnesthFilter: 'surgery',
    skipTempOrderSelection: true,
    preview,
    tempOrderRowScope:
      prescriptionNo || requestId
        ? {
            prescriptionNo: prescriptionNo || undefined,
            requestId: requestId || undefined,
          }
        : undefined,
  });
  // 预览成功只表示已打开预览窗；真正送打在预览内确认，此处不提示「已发送」
  if (result.ok && !preview) {
    ElMessage.success(`已发送打印：手术医嘱，共 ${result.count} 份`);
  }
  return result;
}

/**
 * 麻醉临时医嘱单：医生站已签发全量（含已校对）+ 仅 AA 麻醉轨；无需勾选。
 *
 * @param options 患者
 */
export async function printAnesthesiaTempOrder(
  options: PrintAnesthesiaTempOrderOptions,
): Promise<{ ok: boolean; count: number }> {
  const patient = options.patient;
  const encounterId = preserveApiIdForRequest(patient.id);
  if (!encounterId) {
    ElMessage.warning('患者就诊信息不完整，无法打印');
    return { ok: false, count: 0 };
  }
  const patientId = preserveApiIdForRequest(patient.patientId);
  if (!patientId) {
    ElMessage.warning('患者主键缺失，无法打印麻醉医嘱');
    return { ok: false, count: 0 };
  }
  // 不传开嘱日区间：本就诊全部已签发麻醉临嘱（含已校对），无需勾选
  const result = await printInpatientPrintCenter({
    docType: 'temp_order',
    patients: [patient],
    selectedRows: [],
    dateFrom: '',
    dateTo: '',
    executionDeadline: dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss'),
    // 已签发含已校对：医生站开立全量（排除草稿）+ 已校对字段合并
    orderPrintDataSource: 'doctor_advice',
    tempOrderSurgeryAnesthFilter: 'anesthesia',
    skipTempOrderSelection: true,
  });
  if (result.ok) {
    ElMessage.success(`已发送打印：麻醉医嘱，共 ${result.count} 份`);
  }
  return result;
}
