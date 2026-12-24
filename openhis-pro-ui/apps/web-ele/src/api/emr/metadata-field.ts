/**
 * 元数据字段定义 API（zxplat-emr MetadataFieldAppService）
 */

import type { PageApiResponse } from '#/types/api-response';

import type { EmrMetadataField } from '#/utils/emr/types';

import { publicRequestClient } from '#/api/request';

/** 静态预设选项（select / multi_select）；须含 code + label，落盘可取名码 */
export interface MetadataFieldOptionItem {
  code?: string;
  label?: string;
  [key: string]: unknown;
}

/** 医保/抽取别名；key 如 adminfo_mdtrtsn；from = code | label */
export interface MetadataFieldChsKeyItem {
  key: string;
  from: 'code' | 'label';
}

export interface MetadataFieldDto {
  id?: number | string;
  fieldKey?: string;
  label?: string;
  dataType?: string;
  editableDefault?: boolean;
  isRequired?: boolean;
  allowDelete?: boolean;
  /** text / date / datetime / select / multi_select */
  controlType?: string;
  options?: MetadataFieldOptionItem[] | null;
  /** 医保/抽取目标；空=不参与上报；改此项不刷病历 */
  chsKeys?: MetadataFieldChsKeyItem[] | null;
  valueSource?: string;
  sourcePath?: string;
  sourceConfig?: Record<string, unknown> | null;
  defaultValue?: string;
  maskRule?: string;
  formatPattern?: string;
  sortOrder?: number;
  isEnabled?: boolean;
  remark?: string;
}

export interface QueryMetadataFieldParams {
  pageNo?: number;
  pageSize?: number;
  keyword?: string;
  valueSource?: string;
  isEnabled?: boolean;
}

export interface QueryEnabledMetadataFieldParams {
  keyword?: string;
}

export interface GetMetadataFieldParams {
  id: string;
}

export interface CreateMetadataFieldParams {
  fieldKey: string;
  label: string;
  dataType?: string;
  editableDefault?: boolean;
  isRequired?: boolean;
  allowDelete?: boolean;
  controlType?: string;
  options?: MetadataFieldOptionItem[];
  chsKeys?: MetadataFieldChsKeyItem[];
  valueSource: string;
  sourcePath?: string;
  sourceConfig?: Record<string, unknown>;
  defaultValue?: string;
  maskRule?: string;
  formatPattern?: string;
  sortOrder?: number;
  isEnabled?: boolean;
  remark?: string;
}

export interface UpdateMetadataFieldParams {
  id: string;
  label?: string;
  dataType?: string;
  editableDefault?: boolean;
  isRequired?: boolean;
  allowDelete?: boolean;
  controlType?: string;
  options?: MetadataFieldOptionItem[];
  chsKeys?: MetadataFieldChsKeyItem[];
  valueSource?: string;
  sourcePath?: string;
  sourceConfig?: Record<string, unknown>;
  defaultValue?: string;
  maskRule?: string;
  formatPattern?: string;
  sortOrder?: number;
  isEnabled?: boolean;
  remark?: string;
}

export interface DeleteMetadataFieldParams {
  id: string;
}

export interface CheckMetadataFieldReferenceParams {
  fieldKey: string;
}

export interface MetadataFieldReferenceDto {
  referenced?: boolean;
  templateNames?: string[];
}

export function mapMetadataFieldDtoToEmr(dto: MetadataFieldDto): EmrMetadataField {
  const fieldKey = String(dto.fieldKey ?? '').trim();
  const valueSource = String(dto.valueSource ?? '').trim();
  const formatPattern = String(dto.formatPattern ?? '').trim();
  return {
    fieldKey,
    label: String(dto.label ?? fieldKey).trim() || fieldKey,
    editable: dto.editableDefault !== false,
    dataType: String(dto.dataType ?? '').trim() || undefined,
    controlType: String(dto.controlType ?? '').trim() || undefined,
    required: dto.isRequired === true,
    allowDelete: dto.allowDelete !== false,
    options: Array.isArray(dto.options) ? dto.options : undefined,
    ...(formatPattern ? { formatPattern } : {}),
    ...(valueSource ? { valueSource } : {}),
  };
}

export async function getMetadataFieldListApi(params: QueryMetadataFieldParams) {
  return publicRequestClient.post<PageApiResponse<MetadataFieldDto>>(
    '/metadataField/getList',
    params,
  );
}

export async function getEnabledMetadataFieldListApi(params?: QueryEnabledMetadataFieldParams) {
  return publicRequestClient.post<MetadataFieldDto[]>(
    '/metadataField/getEnabledList',
    params ?? {},
  );
}

export async function getMetadataFieldByIdApi(params: GetMetadataFieldParams) {
  return publicRequestClient.post<MetadataFieldDto>('/metadataField/getById', params);
}

export async function createMetadataFieldApi(params: CreateMetadataFieldParams) {
  return publicRequestClient.post<MetadataFieldDto>('/metadataField/create', params);
}

export async function updateMetadataFieldApi(params: UpdateMetadataFieldParams) {
  return publicRequestClient.post<MetadataFieldDto>('/metadataField/update', params);
}

export async function deleteMetadataFieldApi(params: DeleteMetadataFieldParams) {
  return publicRequestClient.post<void>('/metadataField/delete', params);
}

export async function checkMetadataFieldReferenceApi(params: CheckMetadataFieldReferenceParams) {
  return publicRequestClient.post<MetadataFieldReferenceDto>(
    '/metadataField/checkReference',
    params,
  );
}
