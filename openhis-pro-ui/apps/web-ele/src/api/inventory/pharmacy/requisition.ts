/**
 * 药房请领单 — 对接 {@code POST /api/app/inventoryPharmacyRequisition/<method>}
 */
import type { ApiOptionItem, ApiResponse } from '#/types/api-response';

import { requestClient } from '#/api/request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import {
  filterWorkbenchListRowsByDateRange,
  filterWorkbenchListRowsByKeyword,
  INV_ALL_PHARMACIES_LABEL,
  mapInitOptionDtoToApiItems,
  mapInitOptionsToCabinetRowsWithAll,
  resolveWorkbenchListPurposeLocationId,
  resolveOptionalWorkbenchLocationStoreId,
} from '#/utils/inventory/inventory-workbench-list';

const BASE = '/inventoryPharmacyRequisition';

// --- DTO（与 Java 驼峰一致）---

/** 与后端 {@link com.zxplat.framework.core.application.dto.OptionDto} 同构。 */
export interface PharmacyRequisitionOptionDto {
  sort?: string | number;
  value?: string;
  label?: string;
}

export interface LoadPharmacyRequisitionFormInitRequest {}

export interface LoadPharmacyRequisitionFormInitResponse {
  pharmacyLocationOptions: PharmacyRequisitionOptionDto[];
  warehouseLocationOptions: PharmacyRequisitionOptionDto[];
  statusOptions?: PharmacyRequisitionOptionDto[];
}

export interface PharmacyRequisitionListRowDto {
  busNo?: string;
  typeEnum?: string | number;
  statusEnum?: string | number;
  sourceLocationId?: number | string;
  sourceLocationName?: string;
  purposeLocationId?: number | string;
  purposeLocationName?: string;
  applyTime?: string;
  occurrenceTime?: string;
  applicantId?: number | string;
  creatorName?: string;
  approverName?: string;
  totalAmount?: number | string;
}

export interface PagePharmacyRequisitionsRequest {
  /** 目的药房，对应读模型 purpose_location_id；0 表示全部 */
  purposeLocationId: number | string;
  statusEnum?: string | number;
  keyword?: string;
  applyTimeFrom?: string;
  applyTimeTo?: string;
  pageNo: number;
  pageSize: number;
  typeEnum?: string | number;
}

export interface WarehouseDocumentDetailRowDto {
  id?: number;
  busNo?: string;
  typeEnum?: number;
  statusEnum?: number;
  sourceLocationId?: number;
  purposeLocationId?: number;
  supplierId?: number;
  itemId?: number;
  itemTable?: string;
  itemQuantity?: number;
  unitCode?: string;
  applyTime?: string;
  totalPrice?: number;
}

export interface PagePharmacyRequisitionsResponse {
  total?: number;
  totalCount?: number;
  content?: PharmacyRequisitionListRowDto[];
}

export interface GetPharmacyRequisitionDetailRequest {
  busNo: string;
}

export interface PharmacyRequisitionDetailLineDto {
  id?: number | string;
  itemTable?: string;
  itemId?: number | string;
  inventoryItemId?: number | string;
  itemQuantity?: number;
  unitCode?: string;
  unitCodeDictText?: string;
  productName?: string;
  specification?: string;
  manufacturer?: string;
  lotNumber?: string;
  startTime?: string;
  endTime?: string;
  traceNo?: string;
  price?: number;
  totalPrice?: number;
  remake?: string;
  occurrenceTime?: string;
  productCatalog?: { unitBands?: unknown };
  sourceLocationStoreId?: number | string;
  sourceLocationStoreName?: string | null;
  purposeLocationStoreId?: number | string;
  purposeLocationStoreName?: string | null;
}

export interface GetPharmacyRequisitionDetailResponse {
  busNo?: string;
  typeEnum?: number;
  statusEnum?: number;
  sourceLocationId?: number;
  purposeLocationId?: number;
  sourceLocationStoreId?: number | string;
  purposeLocationStoreId?: number | string;
  sourceTypeEnum?: number;
  purposeTypeEnum?: number;
  categoryEnum?: number;
  lines: PharmacyRequisitionDetailLineDto[];
}

export interface PharmacyRequisitionLineDto {
  itemTable?: string;
  itemId?: number | string;
  inventoryItemId?: number | string;
  itemQuantity?: number;
  unitCode?: string;
  lotNumber?: string;
  startTime?: string;
  endTime?: string;
  traceNo?: string;
  price?: number;
  totalPrice?: number;
  occurrenceTime?: string;
  reason?: string;
  remake?: string;
  sourceLocationStoreId?: number | string;
  purposeLocationStoreId?: number | string;
}

export interface CreatePharmacyRequisitionRequest {
  sourceLocationId: number | string;
  purposeLocationId: number | string;
  /** @deprecated 货位已下沉明细行 */
  sourceLocationStoreId?: number | string;
  /** @deprecated 货位已下沉明细行 */
  purposeLocationStoreId?: number | string;
  sourceTypeEnum: string | number;
  purposeTypeEnum: string | number;
  categoryEnum?: string | number;
  practitionerId: number | string;
  lines: PharmacyRequisitionLineDto[];
  typeEnum?: string | number;
}

export interface UpdatePharmacyRequisitionRequest {
  busNo: string;
  sourceLocationId: number | string;
  purposeLocationId: number | string;
  sourceLocationStoreId?: number | string;
  purposeLocationStoreId?: number | string;
  sourceTypeEnum: string | number;
  purposeTypeEnum: string | number;
  categoryEnum?: string | number;
  practitionerId: number | string;
  lines: PharmacyRequisitionLineDto[];
  typeEnum?: string | number;
}

export interface CreatePharmacyRequisitionResponse {
  busNo?: string;
  statusEnum?: number;
}

export interface UpdatePharmacyRequisitionResponse {
  busNo?: string;
  statusEnum?: number;
}

export interface SubmitPharmacyRequisitionApprovalRequest {
  busNo: string;
  applyClock?: string;
}

export interface WithdrawPharmacyRequisitionApprovalRequest {
  busNo: string;
}

export interface SubmitPharmacyRequisitionApprovalResponse {
  success?: boolean;
  statusEnum?: number;
}

export interface WithdrawPharmacyRequisitionApprovalResponse {
  success?: boolean;
  statusEnum?: number;
}

export interface AgreePharmacyRequisitionRequest {
  busNo: string;
  operatorId?: number;
}

export interface AgreePharmacyRequisitionResponse {
  busNo?: string;
  stockOutBusNo?: string;
  pharmacyStockInBusNo?: string;
}

export interface RejectPharmacyRequisitionRequest {
  busNo: string;
  rejectReason?: string;
  operatorId?: number;
}

export interface RemovePharmacyRequisitionRequest {
  busNo: string;
}

export interface PageProductsForPharmacyRequisitionRequest {
  productTableName?: string;
  keyword?: string;
  categoryCode?: string;
  activeFlag?: boolean;
  supplierId?: number;
  manufacturer?: string;
  includeInventory?: boolean;
  sourceLocationId?: number;
  /** true=仅返回账面量>0；false/未传=含零库存 */
  positiveQuantityOnly?: boolean;
  pageNo: number;
  pageSize: number;
  sortField?: string;
  sortOrder?: string;
}

export interface ProductDefinitionItemDto {
  productDefinitionId?: number | string;
  productTableName?: string;
  productName?: string;
  merchandiseName?: string;
  specification?: string;
  unitCode?: string;
  minUnitCode?: string;
  categoryCode?: string;
  price?: number;
  purchasePrice?: number;
  purchaseUnitPrice?: number;
  manufacturer?: string;
  lotNumber?: string;
  expirationDate?: string;
  inventoryItemId?: number | string;
  availableQuantity?: number;
  pyStr?: string;
  wbStr?: string;
}

export interface PageProductsForPharmacyRequisitionResponse {
  total?: number;
  records: ProductDefinitionItemDto[];
}

// --- 与后端 SupplyType / SupplyRequestType / SupplyCategory getCode() 字符串一致 ---

/** {@link com.zxplat.domain.share.enums.SupplyType#PHARMACY_REQUISITION} */
export const PHA_REQUISITION_TYPE_ENUM = 'PHARMACY_REQUISITION';
/** 源：药库 CABINET */
export const PHA_REQUISITION_SOURCE_TYPE_ENUM = 'CABINET';
/** 目的：药房 PHARMACY */
export const PHA_REQUISITION_PURPOSE_TYPE_ENUM = 'PHARMACY';
/** {@link com.zxplat.domain.share.enums.SupplyCategory#STOCK_SUPPLY} */
export const PHA_REQUISITION_CATEGORY_ENUM = 'STOCK_SUPPLY';

// --- API ---

export async function loadPharmacyRequisitionFormInitApi(
  body?: LoadPharmacyRequisitionFormInitRequest,
) {
  return requestClient.post<ApiResponse<LoadPharmacyRequisitionFormInitResponse>>(
    `${BASE}/loadPharmacyRequisitionFormInit`,
    body ?? {},
  );
}

export async function pagePharmacyRequisitionsApi(body: PagePharmacyRequisitionsRequest) {
  return requestClient.post<ApiResponse<PagePharmacyRequisitionsResponse>>(
    `${BASE}/pagePharmacyRequisitions`,
    body,
  );
}

export async function getPharmacyRequisitionDetailApi(body: GetPharmacyRequisitionDetailRequest) {
  return requestClient.post<ApiResponse<GetPharmacyRequisitionDetailResponse>>(
    `${BASE}/getPharmacyRequisitionDetail`,
    body,
  );
}

export async function createPharmacyRequisitionApi(body: CreatePharmacyRequisitionRequest) {
  return requestClient.post<ApiResponse<CreatePharmacyRequisitionResponse>>(
    `${BASE}/createPharmacyRequisition`,
    body,
  );
}

export async function updatePharmacyRequisitionApi(body: UpdatePharmacyRequisitionRequest) {
  return requestClient.post<ApiResponse<UpdatePharmacyRequisitionResponse>>(
    `${BASE}/updatePharmacyRequisition`,
    body,
  );
}

export async function submitPharmacyRequisitionApprovalApi(
  body: SubmitPharmacyRequisitionApprovalRequest,
) {
  return requestClient.post<ApiResponse<SubmitPharmacyRequisitionApprovalResponse>>(
    `${BASE}/submitPharmacyRequisitionApproval`,
    body,
  );
}

export async function withdrawPharmacyRequisitionApprovalApi(
  body: WithdrawPharmacyRequisitionApprovalRequest,
) {
  return requestClient.post<ApiResponse<WithdrawPharmacyRequisitionApprovalResponse>>(
    `${BASE}/withdrawPharmacyRequisitionApproval`,
    body,
  );
}

export async function agreePharmacyRequisitionApi(body: AgreePharmacyRequisitionRequest) {
  return requestClient.post<ApiResponse<AgreePharmacyRequisitionResponse>>(
    `${BASE}/agreePharmacyRequisition`,
    body,
  );
}

export async function rejectPharmacyRequisitionApi(body: RejectPharmacyRequisitionRequest) {
  return requestClient.post<ApiResponse<{ success?: boolean }>>(
    `${BASE}/rejectPharmacyRequisition`,
    body,
  );
}

export async function removePharmacyRequisitionApi(body: RemovePharmacyRequisitionRequest) {
  return requestClient.post<ApiResponse<{ success?: boolean }>>(
    `${BASE}/removePharmacyRequisition`,
    body,
  );
}

export async function pageProductsForPharmacyRequisitionApi(
  body: PageProductsForPharmacyRequisitionRequest,
) {
  return requestClient.post<ApiResponse<PageProductsForPharmacyRequisitionResponse>>(
    `${BASE}/pageProductsForPharmacyRequisition`,
    body,
  );
}

/** init 源药库下拉 → ApiOptionItem（单头选源库）。 */
export function mapPharmacyRequisitionWarehouseOptionsToApiItems(
  list?: PharmacyRequisitionOptionDto[],
): ApiOptionItem[] {
  return mapInitOptionDtoToApiItems(list);
}

/** init 目的药房下拉 → ApiOptionItem（单头选目的药房）。 */
export function mapPharmacyRequisitionPharmacyOptionsToApiItems(
  list?: PharmacyRequisitionOptionDto[],
): ApiOptionItem[] {
  return mapInitOptionDtoToApiItems(list);
}

/** init 目的药房下拉 → 侧栏 cabinet 行（含「全部药房」）。 */
export function mapPharmacyRequisitionInitToCabinetRows(
  list?: PharmacyRequisitionOptionDto[],
): Record<string, unknown>[] {
  return mapInitOptionsToCabinetRowsWithAll(list ?? [], INV_ALL_PHARMACIES_LABEL);
}

/** 列表行 → 侧栏卡片队列字段（制单人/审批人/总金额 enrich 对齐进货单）。 */
export function mapPharmacyRequisitionListRowToQueueCard(
  r: PharmacyRequisitionListRowDto,
): Record<string, unknown> {
  return {
    ...r,
    supplyBusNo: r.busNo,
    applicantId_dictText: r.creatorName ?? '',
    approverId_dictText: r.approverName ?? '',
    totalPrice: r.totalAmount,
    totalAmount: r.totalAmount,
  };
}

/** 工作站左侧列表：purposeLocationId=0 表示全部；日期/关键字在前端筛。 */
export async function pagePharmacyRequisitionWorkbenchListApi(params: {
  purposeLocationId?: number | string;
  typeEnum?: string | number;
  keyword?: string;
  applyTimeBegin?: string;
  applyTimeEnd?: string;
  pageNo?: number;
  pageSize?: number;
}): Promise<{ records: Record<string, unknown>[]; total: number }> {
  const res = await pagePharmacyRequisitionsApi({
    purposeLocationStoreId: resolveOptionalWorkbenchLocationStoreId(params?.purposeLocationStoreId),
    purposeLocationId: resolveWorkbenchListPurposeLocationId(params.purposeLocationId),
    typeEnum: params.typeEnum ?? PHA_REQUISITION_TYPE_ENUM,
    keyword: params.keyword?.trim() || undefined,
    pageNo: params.pageNo ?? 1,
    pageSize: params.pageSize ?? 200,
  });
  const { content, totalCount } = parsePagedRowsFromApiData<PharmacyRequisitionListRowDto>(
    res.data,
  );
  const dateFiltered = filterWorkbenchListRowsByDateRange(
    content,
    params.applyTimeBegin,
    params.applyTimeEnd,
  );
  const records = filterWorkbenchListRowsByKeyword(
    dateFiltered as Record<string, unknown>[],
    params.keyword,
  ).map((r) => mapPharmacyRequisitionListRowToQueueCard(r as PharmacyRequisitionListRowDto));
  const filtered = (params.applyTimeBegin && params.applyTimeEnd) || params.keyword?.trim();
  return { records, total: filtered ? records.length : totalCount };
}
