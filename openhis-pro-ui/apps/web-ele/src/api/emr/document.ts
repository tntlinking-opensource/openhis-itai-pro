/**
 * 文书 API（zxplat-emr DocumentAppService）
 */

import type { PageApiResponse, PageParams } from '#/types/api-response';

import { publicRequestClient } from '#/api/request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

/** 文书正文：后端 content 为 JSON 字符串 */
export function serializeEmrDocumentContent(content: unknown): string {
  if (content === undefined || content === null) return '{}';
  if (typeof content === 'string') return content;
  return JSON.stringify(content);
}

export interface DocumentContentDto {
  id?: number | string;
  patientId?: string;
  encounterId?: string;
  documentTypeCode?: string;
  /** 文书类型显示名（页眉 `{documentTitle}` 回退用） */
  documentTypeName?: string;
  title?: string;
  status?: string;
  content?: Record<string, unknown> | string | null;
  readOnly?: boolean;
  metadataValues?: Record<string, string>;
}

export interface GetDocumentContentParams {
  /** 雪花 ID 须用字符串传参 */
  documentId?: string;
  patientId?: string;
  encounterId?: string;
  documentTypeCode?: string;
}

export interface CreateDocumentParams {
  patientId: string;
  encounterId?: string;
  documentTypeCode: string;
  /** 雪花 ID 须用字符串传参 */
  templateId?: string;
}

export interface SaveDocumentParams {
  /** 雪花 ID 须用字符串传参 */
  documentId: string;
  content: unknown;
  saveVersion?: boolean;
}

export interface SaveDocumentResult {
  documentId?: number | string;
  newVersionNumber?: number;
}

/** 文书列表项（摘要） */
export interface DocumentSummaryDto {
  id?: number | string;
  patientId?: string;
  encounterId?: string;
  documentTypeCode?: string;
  documentTypeName?: string;
  title?: string;
  status?: string;
  createdAt?: string;
  updatedAt?: string;
  createdBy?: number | string;
  updatedBy?: number | string;
  /** 创建时使用的模板 ID（挂到模板树下） */
  sourceTemplateId?: number | string;
  /** 就诊科室名称 */
  deptName?: string;
  /** 保存人显示名 */
  savedByName?: string;
  /** 主诉摘要（列表树展示；无则空） */
  chiefComplaint?: string;
}

export interface QueryDocumentParams extends PageParams {
  patientId: string;
  encounterId?: string;
  /** 显式多就诊过滤；通常由服务端 includeLinkedEncounters 展开 */
  encounterIds?: string[];
  /** 为 true 时按门诊/住院 amb_encounter_id 关联展开就诊并集 */
  includeLinkedEncounters?: boolean;
  documentTypeCode?: string;
  status?: string;
  keyword?: string;
}

export async function getDocumentContentApi(params: GetDocumentContentParams) {
  return publicRequestClient.post<DocumentContentDto>('/document/getContent', params);
}

export async function createDocumentApi(params: CreateDocumentParams) {
  return publicRequestClient.post<DocumentContentDto>('/document/create', params);
}

export async function saveDocumentApi(params: SaveDocumentParams) {
  return publicRequestClient.post<SaveDocumentResult>('/document/save', {
    documentId: params.documentId,
    content: serializeEmrDocumentContent(params.content),
    saveVersion: params.saveVersion,
  });
}

/** 修改已写文书显示标题（侧栏/Tab；不改正文） */
export interface UpdateDocumentTitleParams {
  /** 雪花 ID 须用字符串传参 */
  documentId: string;
  /** 新标题（去空白后非空） */
  title: string;
}

/** 改文书标题 → POST /document/updateTitle */
export async function updateDocumentTitleApi(params: UpdateDocumentTitleParams) {
  return publicRequestClient.post<DocumentSummaryDto>('/document/updateTitle', {
    documentId: preserveApiIdForRequest(params.documentId),
    title: (params.title ?? '').trim(),
  });
}

/** 已归档病历提交修改：快照当前正文后进入同一归档审批队列 */
export async function submitRevisedArchiveApi(params: SaveDocumentParams) {
  return publicRequestClient.post<void>('/document/submitRevisedArchive', {
    documentId: preserveApiIdForRequest(params.documentId),
    content: serializeEmrDocumentContent(params.content),
  });
}

export async function getDocumentListApi(params: QueryDocumentParams) {
  return publicRequestClient.post<PageApiResponse<DocumentSummaryDto>>('/document/getList', params);
}

export interface DeleteDocumentParams {
  /** 雪花 ID，必须以字符串提交 */
  documentId: string;
}

/** 软删除文书 → POST /document/delete（体为 { value }） */
export async function deleteDocumentApi(params: DeleteDocumentParams) {
  return publicRequestClient.post<void>('/document/delete', {
    value: preserveApiIdForRequest(params.documentId),
  });
}

/** 文书版本摘要 */
export interface DocumentVersionDto {
  id?: number | string;
  documentId?: number | string;
  versionNumber?: number;
  createdAt?: string;
  createdBy?: number | string;
}

export interface GetDocumentVersionListParams {
  documentId: string;
}

export interface GetDocumentVersionContentParams {
  documentId: string;
  versionId?: string;
  versionNumber?: number;
}

/** 文书版本列表 → POST /document/getVersionList */
export async function getDocumentVersionListApi(params: GetDocumentVersionListParams) {
  return publicRequestClient.post<DocumentVersionDto[]>('/document/getVersionList', {
    documentId: preserveApiIdForRequest(params.documentId),
  });
}

/** 历史版本正文 → POST /document/getVersionContent */
export async function getDocumentVersionContentApi(params: GetDocumentVersionContentParams) {
  return publicRequestClient.post<DocumentContentDto>('/document/getVersionContent', {
    documentId: preserveApiIdForRequest(params.documentId),
    versionId: params.versionId ? preserveApiIdForRequest(params.versionId) : undefined,
    versionNumber: params.versionNumber,
  });
}
