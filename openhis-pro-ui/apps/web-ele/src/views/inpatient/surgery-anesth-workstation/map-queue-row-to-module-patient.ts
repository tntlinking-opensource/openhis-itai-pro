/**
 * 手麻队列卡片 → 护士站右侧模块统一患者入参。
 */
import type { SurgeryAnesthWorkstationPatientQueueItemDto } from '#/api/inpatient/surgery-anesth-workstation/surgery-anesth-workstation.types';
import type { NurseStationModulePatient } from '#/views/inpatient/nurse-station/components/nurse-station-module-patient.types';

/**
 * 从年龄展示文案解析数字（如「25岁」→ 25）。
 *
 * @param ageText 年龄文案
 * @return 非负整数；无法解析为 0
 */
function parseAgeNumber(ageText: string | undefined): number {
  const raw = String(ageText ?? '').trim();
  if (!raw) {
    return 0;
  }
  const match = raw.match(/\d+/);
  if (!match) {
    return 0;
  }
  const n = Number(match[0]);
  if (!Number.isFinite(n) || n < 0) {
    return 0;
  }
  return Math.floor(n);
}

/**
 * 队列行映射为护士站模块患者（id=encounterId）。
 *
 * <p>补全诊断/费用性质/险种/病房/余额，供费用清单等信息条与护士站同口径展示。</p>
 *
 * @param row 手麻队列行
 * @return 模块患者；缺 encounterId 时 null
 */
export function mapQueueRowToModulePatient(
  row: SurgeryAnesthWorkstationPatientQueueItemDto | undefined,
): NurseStationModulePatient | null {
  if (!row) {
    return null;
  }
  const encounterId = String(row.encounterId ?? '').trim();
  if (!encounterId) {
    return null;
  }
  return {
    id: encounterId,
    patientId: String(row.patientId ?? '').trim() || undefined,
    accountId: String(row.accountId ?? '').trim() || undefined,
    encounterBusNo: String(row.encounterBusNo ?? '').trim() || undefined,
    admissionAt: String(row.startTime ?? '').trim() || undefined,
    inWardAt: String(row.startTime ?? '').trim() || undefined,
    bedNo: String(row.bedName ?? '').trim(),
    name: String(row.patientName ?? '').trim() || '—',
    gender: String(row.genderEnumText ?? '').trim() || '—',
    age: parseAgeNumber(row.ageText),
    nurseLevel: '',
    feeType: String(row.contractDisplay ?? '').trim() || undefined,
    insutype: String(row.insutype ?? '').trim() || undefined,
    attendingDoctorName: String(row.attendingDoctorName ?? '').trim() || undefined,
    primaryNurseName: String(row.primaryNurseName ?? '').trim() || undefined,
    diagnosis: String(row.diagnosisSummary ?? '').trim() || undefined,
    organizationName: String(row.organizationName ?? '').trim() || undefined,
    organizationId: String(row.organizationId ?? '').trim() || undefined,
    regionName: String(row.wardName ?? '').trim() || '—',
    wardName: String(row.houseName ?? '').trim() || '—',
    pendingAudit: 0,
    pendingExecute: 0,
    availableBalance: row.availableBalance,
    accountBalance: row.accountBalance,
    accountBalanceSummaryText: String(row.accountBalanceSummaryText ?? '').trim() || undefined,
    accountBalanceSubText: String(row.accountBalanceSubText ?? '').trim() || undefined,
    lowBalanceWarning: row.lowBalanceWarning === true,
    riskTags: [],
    statusEnum: String(row.statusEnum ?? '').trim() || undefined,
  };
}
