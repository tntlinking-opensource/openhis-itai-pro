import type { AdmissionDiagnosisSubmitDto } from '#/api/inpatient-registration';

import type { AdmissionDiagnosisFormState } from '../admission-diagnosis.types';

import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

/** 校验入院诊断表单是否已选完整（西医单条 / 中医疾病或证候至少一侧）。 */
export function validateAdmissionDiagnosisFormState(
  state: AdmissionDiagnosisFormState,
): string | null {
  if (state.readonlyDisplay?.trim()) {
    return null;
  }
  if (state.medicineType === 'western') {
    if (!preserveApiIdForRequest(state.westernDefinitionId)) {
      return '请选择入院诊断';
    }
    return null;
  }
  const diseaseId = preserveApiIdForRequest(state.tcmDiseaseDefinitionId);
  const syndromeId = preserveApiIdForRequest(state.tcmSyndromeDefinitionId);
  if (!diseaseId && !syndromeId) {
    return '请选择中医疾病或证候';
  }
  return null;
}

/**
 * 组装入院诊断提交行。
 * 西医：单条主诊断；中医：已选的疾病/证候各一条，共用 {@code tcmFlag=true}，组号由后端分配。
 * 仅疾病时疾病行主诊；仅证候时证候行主诊；两者都选时疾病行主诊。
 * 诊断描述仅当用户填写时提交，不回落目录名。
 */
export function buildAdmissionDiagnosesFromFormState(
  state: AdmissionDiagnosisFormState,
  options: {
    prefilledEncounterDiagnosisId?: string;
    prefilledWesternDefinitionId?: string;
  } = {},
): AdmissionDiagnosisSubmitDto[] {
  if (state.readonlyDisplay?.trim()) {
    return [];
  }

  const userDescription = state.diagnosisDescription.trim();

  if (state.medicineType === 'tcm') {
    const diseaseDefinitionId = preserveApiIdForRequest(state.tcmDiseaseDefinitionId);
    const syndromeDefinitionId = preserveApiIdForRequest(state.tcmSyndromeDefinitionId);
    if (!diseaseDefinitionId && !syndromeDefinitionId) {
      return [];
    }
    const descriptionPayload = userDescription ? { description: userDescription } : {};
    const rows: AdmissionDiagnosisSubmitDto[] = [];
    if (diseaseDefinitionId) {
      rows.push({
        primaryFlag: true,
        conditionDefinitionId: diseaseDefinitionId,
        tcmFlag: true,
        ...descriptionPayload,
      });
    }
    if (syndromeDefinitionId) {
      rows.push({
        primaryFlag: !diseaseDefinitionId,
        conditionDefinitionId: syndromeDefinitionId,
        tcmFlag: true,
        ...descriptionPayload,
      });
    }
    return rows;
  }

  const conditionDefinitionId = preserveApiIdForRequest(state.westernDefinitionId);
  if (!conditionDefinitionId) {
    return [];
  }
  const prefilledDefId = preserveApiIdForRequest(options.prefilledWesternDefinitionId);
  const prefilledEdId =
    preserveApiIdForRequest(options.prefilledEncounterDiagnosisId) ||
    preserveApiIdForRequest(state.encounterDiagnosisId);
  const encounterDiagnosisId =
    !prefilledDefId || prefilledDefId === conditionDefinitionId ? prefilledEdId : undefined;
  return [
    {
      primaryFlag: true,
      conditionDefinitionId,
      tcmFlag: false,
      ...(encounterDiagnosisId ? { encounterDiagnosisId } : {}),
      ...(userDescription ? { description: userDescription } : {}),
    },
  ];
}
