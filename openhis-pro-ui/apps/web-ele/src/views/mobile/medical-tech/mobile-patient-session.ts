import type { MedicalTechPatientQueueItemDto } from '#/api/medical-tech/medical-tech-execution.types';

const STORAGE_KEY = 'zxplat-m-mt-patient';

/** 队列跳转执行页前暂存患者摘要（刷新可回读） */
export function stashMobileMedicalTechPatient(row: MedicalTechPatientQueueItemDto) {
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(row));
  } catch {
    // ignore quota / private mode
  }
}

/** 读取并校验与 encounterId 一致的患者摘要 */
export function readMobileMedicalTechPatient(
  encounterId: string,
): MedicalTechPatientQueueItemDto | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as MedicalTechPatientQueueItemDto;
    if (String(parsed?.encounterId ?? '') !== String(encounterId)) {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

export function clearMobileMedicalTechPatient() {
  try {
    sessionStorage.removeItem(STORAGE_KEY);
  } catch {
    // ignore
  }
}
