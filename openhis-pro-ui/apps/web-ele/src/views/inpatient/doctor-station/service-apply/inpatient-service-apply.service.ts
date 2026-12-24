import type {
  DoctorStationAdviceCatalogRowDto,
  SaveDoctorStationServiceApplyFormRequest,
} from '#/api/doctor-station/advice.types';
import type { EncounterDiagnosisRowDto } from '#/api/doctor-station/diagnosis.types';
import type { ServiceApplyKind } from '#/views/outpatient/doctor-station/service-apply/service-apply.types';

import {
  httpInitInpatientDoctorStationAdvice,
  httpListInpatientActivityExecutionLocations,
  httpPageInpatientDoctorStationAdviceCatalog,
  httpSaveInpatientDoctorStationServiceApplyForm,
} from '#/api/inpatient/doctor-station/inpatient-doctor-station-advice.http';
import { fetchEncounterDiagnosisDisplayList } from '#/components/doctor-station/diagnosis/services/encounter-diagnosis.service';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { unionPerformOrgOptions } from '#/views/doctor-station/advice-shared/perform-org-options.service';
import {
  SERVICE_APPLY_ACTIVITY_TABLE,
  SERVICE_APPLY_CATALOG_PAGE_SIZE,
} from '#/views/outpatient/doctor-station/service-apply/service-apply.constants';
import type { SaveServiceApplyFormResult } from '#/views/outpatient/doctor-station/service-apply/service-apply.service';

import {
  isValidServiceApplyCatalogRow,
  normalizeSaveServiceApplyFormResult,
  resolveServiceApplyCategoryEnum,
  signServiceApplyRequests as signServiceApplyRequestsShared,
} from '#/views/outpatient/doctor-station/service-apply/service-apply.service';

export {
  buildDetailItems,
  buildSaveServiceApplyFormRequest,
  buildServiceApplyDiagnosisOptions,
  catalogRowCategoryLabel,
  catalogRowKey,
  catalogRowUnitPrice,
  detailTargetIds,
  isValidServiceApplyCatalogRow,
  mergeCatalogDefaultPerformOrgOptions,
  pickDefaultServiceApplyEncounterDiagnosisId,
  resolveDetailTargetTable,
  resolveServiceApplyCategoryEnum,
  resolveServiceApplyDiagnosisIds,
  validateServiceApplySelectedItems,
} from '#/views/outpatient/doctor-station/service-apply/service-apply.service';

export type {
  ServiceApplyInitOptions,
  ServiceApplyOrgOption,
} from '#/views/outpatient/doctor-station/service-apply/service-apply.service';

/** 拉取当前住院就诊已保存诊断行（中医病证组合并展示） */
export async function loadServiceApplyEncounterDiagnosisRows(
  encounterId: string,
  patientId: string,
): Promise<EncounterDiagnosisRowDto[]> {
  return fetchEncounterDiagnosisDisplayList({ encounterId, patientId }, 'inpatient');
}

/** 加载部位/样本下拉（住院 init） */
export async function loadServiceApplyInitOptions(
  encounterId: string,
  patientId: string,
): Promise<
  import('#/views/outpatient/doctor-station/service-apply/service-apply.service').ServiceApplyInitOptions
> {
  const res = await httpInitInpatientDoctorStationAdvice({ encounterId, patientId });
  return {
    bodyStructureOptions: res.bodyStructureOptions ?? [],
    specimenDefinitionOptions: res.specimenDefinitionOptions ?? [],
    medicationRateOptions: res.medicationRateOptions ?? [],
  };
}

/** 分页检索住院申请单可选诊疗项目 */
export async function loadServiceApplyCatalog(params: {
  applyKind: ServiceApplyKind;
  encounterId: string;
  keyword?: string;
  organizationUnitId?: string;
  pageNo?: number;
  pageSize?: number;
  patientId: string;
  /** 业务类型码；空则不按业务类型收窄 */
  typeEnum?: string;
}): Promise<{ rows: DoctorStationAdviceCatalogRowDto[]; totalCount: number }> {
  const res = await httpPageInpatientDoctorStationAdviceCatalog({
    encounterId: params.encounterId,
    patientId: params.patientId,
    organizationUnitId: params.organizationUnitId,
    keyword: params.keyword?.trim() || undefined,
    pageNo: params.pageNo ?? 1,
    pageSize: params.pageSize ?? SERVICE_APPLY_CATALOG_PAGE_SIZE,
    productTableNames: [SERVICE_APPLY_ACTIVITY_TABLE],
    categoryEnum: resolveServiceApplyCategoryEnum(params.applyKind),
    typeEnum: params.typeEnum?.trim() || undefined,
  });
  const { content, totalCount } = parsePagedRowsFromApiData<DoctorStationAdviceCatalogRowDto>(res);
  const rows = content.filter((row) => isValidServiceApplyCatalogRow(row));
  return { rows, totalCount };
}

/** 申请单执行科室：有规则用规则，没规则由接口回落开立科室。 */
export async function loadServiceApplyOrgOptions(params?: {
  activityDefinitionId: string;
  encounterId: string;
  patientId: string;
}): Promise<
  import('#/views/outpatient/doctor-station/service-apply/service-apply.service').ServiceApplyOrgOption[]
> {
  const activityDefinitionId = String(params?.activityDefinitionId ?? '').trim();
  const encounterId = String(params?.encounterId ?? '').trim();
  const patientId = String(params?.patientId ?? '').trim();
  if (!activityDefinitionId || !encounterId || !patientId) {
    return [];
  }
  return mergeServiceApplyOrgOptions({
    activityDefinitionIds: [activityDefinitionId],
    encounterId,
    patientId,
  });
}

/** 整单执行科室：各项目规则并行取并集；都没配时接口回落开立科室。 */
export async function mergeServiceApplyOrgOptions(params?: {
  activityDefinitionIds: string[];
  encounterId: string;
  patientId: string;
}): Promise<
  import('#/views/outpatient/doctor-station/service-apply/service-apply.service').ServiceApplyOrgOption[]
> {
  const encounterId = String(params?.encounterId ?? '').trim();
  const patientId = String(params?.patientId ?? '').trim();
  const activityDefinitionIds = params?.activityDefinitionIds ?? [];
  if (!encounterId || !patientId || activityDefinitionIds.length === 0) {
    return [];
  }
  const uniqueIds = [
    ...new Set(
      activityDefinitionIds
        .map((rawId) => String(rawId ?? '').trim())
        .filter((id) => id.length > 0),
    ),
  ];
  // 并行拉各项目规则；单条失败不拖垮整单（否则下拉「无数据」、有大类也出不来）
  const settled = await Promise.allSettled(
    uniqueIds.map((activityDefinitionId) =>
      httpListInpatientActivityExecutionLocations({
        encounterId,
        patientId,
        activityDefinitionId,
      }),
    ),
  );
  const ruleGroups = settled.map((item) =>
    item.status === 'fulfilled' ? item.value.rules : undefined,
  );
  const merged = unionPerformOrgOptions(ruleGroups);
  if (merged.length === 0 && settled.some((item) => item.status === 'rejected')) {
    const firstReject = settled.find(
      (item): item is PromiseRejectedResult => item.status === 'rejected',
    );
    const reason = firstReject?.reason;
    const message =
      reason instanceof Error && reason.message.trim()
        ? reason.message.trim()
        : '执行科室规则加载失败';
    throw new Error(message);
  }
  return merged;
}

/** 保存住院申请单（可按执行科室拆多张 AR） */
export async function saveServiceApplyForm(
  request: SaveDoctorStationServiceApplyFormRequest,
): Promise<SaveServiceApplyFormResult> {
  const res = await httpSaveInpatientDoctorStationServiceApplyForm(request);
  return normalizeSaveServiceApplyFormResult(res);
}

/** 签发申请单下全部 ServiceRequest 草稿 */
export async function signServiceApplyRequests(params: {
  encounterId: string;
  patientId: string;
  requestIds: string[];
  stationScope?: 'inpatient' | 'outpatient';
}): Promise<void> {
  await signServiceApplyRequestsShared({
    ...params,
    stationScope: params.stationScope ?? 'inpatient',
  });
}
