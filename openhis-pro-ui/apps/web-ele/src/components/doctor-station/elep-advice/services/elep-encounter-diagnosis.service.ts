import type { EncounterDiagnosisRowDto } from '#/api/doctor-station/diagnosis.types';
import type { ElepCatalogItemDto } from '#/api/doctor-station/elep-catalog.types';

/** 本诊诊断中可带入电子处方的候选（须有医保码）。 */
export interface ElepEncounterDiagnosisCandidate {
  encounterDiagnosisId?: string;
  hilistCode: string;
  hilistName: string;
  mainDiagnosisFlag: boolean;
  medicineType?: string;
}

/**
 * 是否西医诊断行（电子处方主诊断优先西医医保码）。
 */
function isWesternDiagnosisRow(row: EncounterDiagnosisRowDto): boolean {
  const kind = String(row.medicineType ?? row.diagnosisKind ?? '')
    .trim()
    .toUpperCase();
  if (!kind) {
    return true;
  }
  return kind === 'WESTERN' || kind === '1' || kind.includes('WEST');
}

/**
 * 从就诊诊断列表筛出可带入电子处方的项（有 ybNo）。
 * 主诊优先，其次按排序号。
 */
export function listElepEncounterDiagnosisCandidates(
  rows: EncounterDiagnosisRowDto[] | null | undefined,
): ElepEncounterDiagnosisCandidate[] {
  const list = Array.isArray(rows) ? rows : [];
  const mapped: ElepEncounterDiagnosisCandidate[] = [];
  for (const row of list) {
    const hilistCode = String(row.ybNo ?? '').trim();
    if (!hilistCode) {
      continue;
    }
    if (!isWesternDiagnosisRow(row)) {
      continue;
    }
    const hilistName = String(
      row.conditionDefinitionName ?? row.conditionCode ?? hilistCode,
    ).trim();
    if (!hilistName) {
      continue;
    }
    mapped.push({
      encounterDiagnosisId: row.encounterDiagnosisId ?? undefined,
      hilistCode,
      hilistName,
      mainDiagnosisFlag: Number(row.mainDiagnosisFlag) === 1,
      medicineType: row.medicineType ?? row.diagnosisKind ?? undefined,
    });
  }
  return mapped.sort((a, b) => {
    if (a.mainDiagnosisFlag !== b.mainDiagnosisFlag) {
      return a.mainDiagnosisFlag ? -1 : 1;
    }
    return a.hilistName.localeCompare(b.hilistName, 'zh-CN');
  });
}

/**
 * 候选 → 电子处方目录项（供 applyDiagnosis / applyDisease）。
 */
export function toElepCatalogItemFromEncounter(
  candidate: ElepEncounterDiagnosisCandidate,
): ElepCatalogItemDto {
  return {
    hilistCode: candidate.hilistCode,
    hilistName: candidate.hilistName,
  };
}
