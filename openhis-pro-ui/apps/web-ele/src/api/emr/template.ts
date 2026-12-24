/**
 * 模板 API（zxplat-emr TemplateAppService）
 */

import type { PageApiResponse } from '#/types/api-response';

import { publicRequestClient } from '#/api/request';
import { stripAllFillableValuesFromContentJson } from '#/utils/emr/patient-metadata';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

import type { DocumentTypeDto, QueryDocumentTypeParams } from './document-type';

/** 模板列表项 */
export interface TemplateDto {
  id?: number | string;
  name?: string;
  code?: string;
  documentTypeCode?: string;
  documentTypeName?: string;
  scopeLevel?: string;
  scopeLevelName?: string;
  organizationId?: number | string;
  organizationName?: string;
  ownerPractitionerId?: number | string;
  /** 个人模板所有者姓名（列表/弹窗展示；后端暂未回填时由前端解析） */
  ownerPractitionerName?: string;
  /** 父文件夹 id（同表）；空=未分组 */
  parentId?: number | string;
  /**
   * 是否为同表文件夹节点。
   * 兼容后端误序列化成 folder 的情况（Boolean isFolder + Lombok）。
   */
  isFolder?: boolean;
  folder?: boolean;
  encounterClassCode?: string;
  encounterClassName?: string;
  isEnabled?: boolean;
  enabled?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

/** 判断模板 DTO 是否为文件夹行 */
export function isEmrTemplateFolder(
  tpl?: Pick<TemplateDto, 'isFolder' | 'folder'> | null,
): boolean {
  return Boolean(tpl?.isFolder || tpl?.folder);
}

/**
 * 模板正文入库：后端 content 为 JSON 字符串。
 * 另存/维护保存时只清空元数据控件值（患者/落款/医护等），保留普通填写框内容；
 * 元数据例外见 TEMPLATE_SAVE_KEEP_VALUE_FIELD_KEYS（默认空）。
 */
export function serializeEmrTemplateContent(content: unknown): string {
  if (content === undefined || content === null) return '{}';
  let doc: unknown = content;
  if (typeof content === 'string') {
    const raw = content.trim();
    if (!raw) return '{}';
    try {
      doc = JSON.parse(raw) as unknown;
    } catch {
      return content;
    }
  }
  return JSON.stringify(stripAllFillableValuesFromContentJson(doc));
}

export interface TemplateContentDto extends TemplateDto {
  content?: Record<string, unknown> | string | null;
}

export interface QueryTemplateParams {
  pageNo: number;
  pageSize: number;
  sortBy?: string;
  sortDirection?: string;
  keyword?: string;
  documentTypeCode?: string;
  scopeLevel?: string;
  encounterClassCode?: string;
  organizationId?: string;
  enabled?: boolean;
}

export interface ListTemplatesForStationParams {
  /** OUTPATIENT | INPATIENT */
  stationKind: string;
  documentTypeCode?: string;
  enabled?: boolean;
}

export interface GetTemplateContentParams {
  templateId: string;
}

export interface CreateTemplateParams {
  name: string;
  /** 可空；空则后端自动生成唯一编码 */
  code?: string;
  documentTypeCode?: string;
  scopeLevel: string;
  encounterClassCode: string;
  organizationId?: string;
  ownerPractitionerId?: string;
  /** 父文件夹 id；空表示未分组 */
  parentId?: string;
  /** true=同表文件夹节点（无正文） */
  folder?: boolean;
  /** 医生站存为模版：仅允许 PERSONAL / DEPARTMENT；所有者与科室取当前登录上下文 */
  fromDoctorStation?: boolean;
  content?: unknown;
  enabled?: boolean;
}

export interface UpdateTemplateParams {
  id: string;
  name?: string;
  code?: string;
  documentTypeCode?: string;
  scopeLevel?: string;
  encounterClassCode?: string;
  organizationId?: string;
  ownerPractitionerId?: string;
  /** 父文件夹 id；配合 parentIdSpecified 覆盖 */
  parentId?: string;
  /** 为 true 时应用 parentId（含清空） */
  parentIdSpecified?: boolean;
  content?: unknown;
  enabled?: boolean;
}

export interface DeleteTemplateParams {
  id: string;
}

export async function getTemplateListApi(params: QueryTemplateParams) {
  const body = {
    ...params,
    organizationId: preserveApiIdForRequest(params.organizationId),
  };
  return publicRequestClient.post<PageApiResponse<TemplateDto>>('/template/getList', body);
}

/** 医生站：按场景与当前用户可见范围加载模板（无 content） */
export async function listTemplatesForStationApi(params: ListTemplatesForStationParams) {
  return publicRequestClient.post<TemplateDto[]>('/template/listForStation', params);
}

export async function getTemplateDocumentTypesApi(params?: QueryDocumentTypeParams) {
  return publicRequestClient.post<DocumentTypeDto[]>('/template/getDocumentTypes', params ?? {});
}

export async function getTemplateContentApi(params: GetTemplateContentParams) {
  return publicRequestClient.post<TemplateContentDto>('/template/getContent', {
    templateId: preserveApiIdForRequest(params.templateId),
  });
}

function buildScopePayload(params: {
  scopeLevel: string;
  encounterClassCode: string;
  organizationId?: string;
  ownerPractitionerId?: string;
}) {
  const scopeLevel = params.scopeLevel.trim();
  const encounterClassCode = params.encounterClassCode.trim();
  // 雪花 ID 必须用字符串提交，禁止 Number() 丢精度（否则个人模板 owner 对不上、listForStation 看不到）
  return {
    scopeLevel,
    encounterClassCode,
    organizationId: preserveApiIdForRequest(params.organizationId),
    ownerPractitionerId: preserveApiIdForRequest(params.ownerPractitionerId),
  };
}

export async function createTemplateApi(params: CreateTemplateParams) {
  const isFolder = Boolean(params.folder);
  return publicRequestClient.post<TemplateContentDto>('/template/create', {
    name: params.name,
    code: params.code,
    documentTypeCode: isFolder ? undefined : params.documentTypeCode,
    // 文件夹无正文；避免默认序列化成 "{}" 落库
    content: isFolder ? undefined : serializeEmrTemplateContent(params.content),
    enabled: params.enabled,
    fromDoctorStation: params.fromDoctorStation,
    parentId: preserveApiIdForRequest(params.parentId),
    folder: isFolder || undefined,
    ...buildScopePayload(params),
  });
}

export async function updateTemplateApi(params: UpdateTemplateParams) {
  return publicRequestClient.post<TemplateContentDto>('/template/update', {
    id: preserveApiIdForRequest(params.id),
    name: params.name,
    code: params.code,
    documentTypeCode: params.documentTypeCode,
    content: params.content !== undefined ? serializeEmrTemplateContent(params.content) : undefined,
    enabled: params.enabled,
    parentId: preserveApiIdForRequest(params.parentId),
    parentIdSpecified: params.parentIdSpecified,
    ...(params.scopeLevel && params.encounterClassCode
      ? buildScopePayload({
          scopeLevel: params.scopeLevel,
          encounterClassCode: params.encounterClassCode,
          organizationId: params.organizationId,
          ownerPractitionerId: params.ownerPractitionerId,
        })
      : {}),
  });
}

export async function deleteTemplateApi(params: DeleteTemplateParams) {
  return publicRequestClient.post<void>('/template/delete', {
    id: preserveApiIdForRequest(params.id),
  });
}
