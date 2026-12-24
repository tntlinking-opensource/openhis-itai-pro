/**
 * 单据种类配置 API（AS-BAS-CFG-002 · DocKindAppService）。
 */
import type { ApiResponse } from '#/types/api-response';

import { requestClient } from '#/api/request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

/** 组织配置行 */
export interface DocKindOrgItem {
  docKindCode?: string;
  enabled?: boolean;
  id?: number | string;
  isDefault?: boolean;
  /** 表单名称（必填） */
  label?: null | string;
  orgId?: number | string;
  /** 组织显示名（列表展示；后端批量回填） */
  orgName?: null | string;
  printTemplateCode?: null | string;
  remark?: null | string;
  sortNo?: number;
  uiKey?: null | string;
}

export interface PageDocKindOrgsParams {
  keyword?: string;
  orgId?: number | string;
  pageNo?: number;
  pageSize?: number;
}

export interface PageResult<T> {
  content?: T[];
  totalCount?: number;
  totalElements?: number;
}

/** 组织配置分页 */
export async function pageDocKindOrgsApi(
  params: PageDocKindOrgsParams,
): Promise<ApiResponse<PageResult<DocKindOrgItem>>> {
  return requestClient.post<ApiResponse<PageResult<DocKindOrgItem>>>(
    '/docKind/pageDocKindOrgs',
    params,
  );
}

/** 编辑组织配置（须带 id） */
export async function upsertDocKindOrgApi(params: DocKindOrgItem) {
  return requestClient.post('/docKind/upsertDocKindOrg', {
    ...params,
    id: params.id ? preserveApiIdForRequest(params.id) : undefined,
    orgId: params.orgId ? preserveApiIdForRequest(params.orgId) : undefined,
  });
}

/** 启停组织配置 */
export async function setDocKindOrgEnabledApi(id: number | string, enabled: boolean) {
  return requestClient.post('/docKind/setDocKindOrgEnabled', {
    id: preserveApiIdForRequest(id),
    enabled,
  });
}
