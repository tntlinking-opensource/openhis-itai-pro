import type { NurseStationModulePatient } from './nurse-station-module-patient.types';

import dayjs from 'dayjs';

import { calcInpatientStayDays } from '#/utils/inpatient/calc-inpatient-stay-days';

/** 护士站模块顶部患者信息条入参（对齐 InpatientPatientInfoHeader）。 */
export interface NurseStationStickyPatientInfo {
  age?: number | string;
  admitAt?: string;
  bedNo?: string;
  diagnosis?: string;
  gender?: string;
  inpatientDays?: number | string;
  inpatientNo?: string;
  inWardAt?: string;
  insuranceType?: string;
  /** 险种码：310 职工医保 / 390 居民医保 / 340 离休 */
  insutype?: string;
  name?: string;
}

/** 将读模型时间格式化为 YYYY-MM-DD HH:mm:ss。 */
function formatNurseStationPatientDateTime(value?: string): string | undefined {
  const text = (value ?? '').trim();
  if (!text) {
    return undefined;
  }
  const parsed = dayjs(text);
  if (parsed.isValid()) {
    return parsed.format('YYYY-MM-DD HH:mm:ss');
  }
  return text;
}

/** 由护士站模块患者入参构造顶部信息条数据。 */
export function buildNurseStationStickyPatientInfoFromModulePatient(
  patient: NurseStationModulePatient,
): NurseStationStickyPatientInfo {
  const admitAt = formatNurseStationPatientDateTime(patient.admissionAt);
  const inWardAt = formatNurseStationPatientDateTime(patient.inWardAt ?? patient.admissionAt);
  return {
    age: patient.age,
    admitAt,
    bedNo: patient.bedNo,
    diagnosis: patient.diagnosis ?? '—',
    gender: patient.gender,
    inpatientDays: calcInpatientStayDays(patient.admissionAt, patient.dischargeAt),
    inpatientNo: patient.encounterBusNo,
    inWardAt,
    insuranceType: patient.feeType ?? '—',
    insutype: patient.insutype,
    name: patient.name,
  };
}

/** 多选或未选时的顶部信息条占位文案。 */
export function buildNurseStationStickyPatientInfoPlaceholder(options: {
  diagnosis: string;
  name: string;
}): NurseStationStickyPatientInfo {
  return {
    diagnosis: options.diagnosis,
    name: options.name,
  };
}
