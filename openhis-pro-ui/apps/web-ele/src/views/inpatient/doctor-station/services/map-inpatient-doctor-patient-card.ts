import type { InpatientPatientCardPayload } from '#/components/outpatient/patient-card.types';

import { formatDateTime } from '@zxplat/utils';

import {
  formatInpatientAccountBalancePrimaryText,
  formatInpatientAccountBalanceSecondaryText,
} from '#/utils/inpatient/account-balance-display';
import { formatInpatientEncounterStatusLabel } from '#/utils/inpatient/encounter-status-display';
import { isPatientAdmittedToday } from '#/utils/inpatient/is-patient-admitted-today';

import type { InpatientDoctorStationPatient } from '../doctorPatientStore';

/** 住院医生站队列行 → 门诊 PatientCard（variant=doctor）住院载荷 */
export function mapInpatientDoctorStationPatientToCardPayload(
  row: InpatientDoctorStationPatient,
): InpatientPatientCardPayload {
  const genderCode = String(row.genderEnum ?? '').trim();
  const gender =
    (row.genderEnumText ?? '').trim() ||
    (genderCode === '1' ? '男' : genderCode === '2' ? '女' : '') ||
    '—';

  const ageRaw = (row.ageText ?? '').trim();
  const age = ageRaw ? ageRaw.replace(/岁\s*$/u, '') : '—';

  const bedRaw = (row.bedName ?? '').trim();
  const bedLabel = bedRaw ? (bedRaw.includes('床') ? bedRaw : `${bedRaw}床`) : '未分床';

  const rawTime = row.startTime ?? row.admissionTime;
  let admissionTime = '—';
  if (rawTime) {
    const formatted = formatDateTime(rawTime);
    admissionTime = formatted && formatted !== '-' ? formatted : String(rawTime);
  }

  const paymentType = (row.contractDisplay ?? '').trim() || undefined;

  return {
    patientType: 'inpatient',
    id: row.encounterId,
    name: row.patientName ?? '',
    gender,
    genderEnum: row.genderEnum ?? null,
    genderEnumText: (row.genderEnumText ?? '').trim() || gender,
    age,
    hospitalizationNo: (row.encounterBusNo ?? '').trim() || undefined,
    admissionTime,
    visitNo: (row.encounterBusNo ?? '').trim() || undefined,
    statusEnum: (row.statusEnum ?? '').trim() || undefined,
    status: formatInpatientEncounterStatusLabel(row.statusEnum, row.statusEnumText),
    paymentType,
    insutype: (row.insutype ?? '').trim() || undefined,
    priority: bedLabel,
    isRegistered: true,
    accountBalanceSummary: formatInpatientAccountBalancePrimaryText(row),
    accountBalanceSub: formatInpatientAccountBalanceSecondaryText(row),
    lowBalanceWarning: row.lowBalanceWarning === true,
    admittedToday: isPatientAdmittedToday(row),
  };
}
