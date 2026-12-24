/**
 * 药库货位分配单 — 对接 ZXPlat {@code POST /api/app/inventoryWarehouseLocationAllocation/<method>}
 */
import type { ApiOptionItem, ApiResponse } from '#/types/api-response';

import { requestClient } from '#/api/request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import {
  filterWorkbenchListRowsByDateRange,
  filterWorkbenchListRowsByKeyword,
  INV_ALL_WAREHOUSES_LABEL,
  mapLocationOptionsToCabinetRows,
  prependAllLocationsCabinetOption,
  resolveWorkbenchListPurposeLocationId,
  resolveOptionalWorkbenchLocationStoreId,
} from '#/utils/inventory/inventory-workbench-list';
import {
  normalizeStocktakeStatusSort,
  stocktakeStatusLabel,
} from '#/utils/inventory/stocktake-doc-actions';

const BASE = '/inventoryWarehouseLocationAllocation';

export const WHS_LOCATION_ALLOCATION_CATEGORY_ENUM = 'STOCK_SUPPLY';

export interface LocationAllocationOptionDto {
  sort?: string;
  value?: string;
  label?: string;
}

export interface LoadLocationAllocationFormInitRequest {}

export interface LoadLocationAllocationFormInitResponse {
  warehouseLocationOptions?: LocationAllocationOptionDto[];
  inboundItemTableTypeOptions?: LocationAllocationOptionDto[];
  statusOptions?: LocationAllocationOptionDto[];
  pharmacistOptions?: LocationAllocationOptionDto[];
  warehouseKeeperOptions?: LocationAllocationOptionDto[];
}

export interface LocationAllocationListRowDto {
  busNo?: string;
  statusEnum?: string | number;
  statusEnumText?: string;
  purposeLocationId?: number | string;
  purposeLocationName?: string;
  itemCount?: number;
  allocateQuantitySum?: number;
  applicantId?: number | string;
  applicantName?: string;
  applyTime?: string;
  approverName?: string;
  rejectReason?: string;
}

export interface PageLocationAllocationsRequest {
  purposeLocationId: number | string;
  locationStoreId?: number | string;
  purposeLocationStoreId?: number | string;
  statusEnum?: string;
  applyTimeFrom?: string;
  applyTimeTo?: string;
  pageNo: number;
  pageSize: number;
}

export interface PageLocationAllocationsResponse {
  total?: number;
  totalCount?: number;
  content?: LocationAllocationListRowDto[];
}

export interface GetLocationAllocationDetailRequest {
  busNo: string;
}

export interface LocationAllocationDetailLineDto {
  lineId?: number | string;
  itemTable?: string;
  itemId?: number | string;
  productName?: string;
  specification?: string;
  manufacturer?: string;
  lotNumber?: string;
  unitCode?: string;
  bookQuantity?: number;
  allocateQuantity?: number;
  price?: number;
  reason?: string;
  remake?: string;
  occurrenceTime?: string;
  supplierId?: number | string;
  productCatalog?: { unitBands?: unknown };
  sourceLocationStoreId?: number | string;
  sourceLocationStoreName?: string;
  purposeLocationStoreId?: number | string;
  purposeLocationStoreName?: string;
}

export interface GetLocationAllocationDetailResponse {
  busNo?: string;
  statusEnum?: string | number;
  purposeLocationId?: number | string;
  purposeLocationName?: string;
  practitionerId?: number | string;
  applicantId?: number | string;
  applyTime?: string;
  lines: LocationAllocationDetailLineDto[];
}

export interface LocationAllocationLineDto {
  itemTable?: string;
  itemId?: number | string;
  inventoryItemId?: number | string;
  allocateQuantity?: number;
  unitCode?: string;
  lotNumber?: string;
  supplierId?: number | string;
  reason?: string;
  remake?: string;
  price?: number;
  occurrenceTime?: string;
  sourceLocationStoreId?: number | string;
  purposeLocationStoreId?: number | string;
}

export interface CreateLocationAllocationRequest {
  purposeLocationId: number | string;
  practitionerId: number | string;
  categoryEnum?: string;
  lines: LocationAllocationLineDto[];
}

export interface CreateLocationAllocationResponse {
  busNo?: string;
  statusEnum?: string | number;
}

export interface UpdateLocationAllocationRequest {
  busNo: string;
  purposeLocationId: number | string;
  practitionerId: number | string;
  categoryEnum?: string;
  lines: LocationAllocationLineDto[];
}

export interface UpdateLocationAllocationResponse {
  busNo?: string;
  statusEnum?: string | number;
}

export interface SubmitLocationAllocationApprovalRequest {
  busNo: string;
}

export interface SubmitLocationAllocationApprovalResponse {
  success?: boolean;
  statusEnum?: string | number;
}

export interface WithdrawLocationAllocationApprovalRequest {
  busNo: string;
}

export interface WithdrawLocationAllocationApprovalResponse {
  success?: boolean;
  statusEnum?: string | number;
}

export interface AgreeLocationAllocationRequest {
  busNo: string;
}

export interface RejectLocationAllocationRequest {
  busNo: string;
  rejectReason?: string;
}

export interface RemoveLocationAllocationRequest {
  busNo: string;
}

export interface PageProductsForLocationAllocationRequest {
  productTableName: string;
  keyword?: string;
  purposeLocationId: number | string;
  positiveQuantityOnly?: boolean;
  pageNo: number;
  pageSize: number;
}

export interface LocationAllocationProductRowDto {
  productTableName?: string;
  productDefinitionId?: number | string;
  productName?: string;
  specification?: string;
  manufacturer?: string;
  lotNumber?: string;
  availableQuantity?: number;
  inventoryItemId?: number | string;
  locationStoreId?: number | string;
  supplierId?: number | string;
  purchaseUnitPrice?: number;
  unitBands?: unknown;
}

export interface PageProductsForLocationAllocationResponse {
  total?: number;
  totalCount?: number;
  content?: LocationAllocationProductRowDto[];
  records?: LocationAllocationProductRowDto[];
}

export async function loadLocationAllocationFormInitApi(
  body?: LoadLocationAllocationFormInitRequest,
) {
  return requestClient.post<ApiResponse<LoadLocationAllocationFormInitResponse>>(
    `${BASE}/loadLocationAllocationFormInit`,
    body ?? {},
  );
}

export async function pageLocationAllocationsApi(body: PageLocationAllocationsRequest) {
  return requestClient.post<ApiResponse<PageLocationAllocationsResponse>>(
    `${BASE}/pageLocationAllocations`,
    body,
  );
}

export async function getLocationAllocationDetailApi(body: GetLocationAllocationDetailRequest) {
  return requestClient.post<ApiResponse<GetLocationAllocationDetailResponse>>(
    `${BASE}/getLocationAllocationDetail`,
    body,
  );
}

export async function createLocationAllocationApi(body: CreateLocationAllocationRequest) {
  return requestClient.post<ApiResponse<CreateLocationAllocationResponse>>(
    `${BASE}/createLocationAllocation`,
    body,
  );
}

export async function updateLocationAllocationApi(body: UpdateLocationAllocationRequest) {
  return requestClient.post<ApiResponse<UpdateLocationAllocationResponse>>(
    `${BASE}/updateLocationAllocation`,
    body,
  );
}

export async function submitLocationAllocationApprovalApi(
  body: SubmitLocationAllocationApprovalRequest,
) {
  return requestClient.post<ApiResponse<SubmitLocationAllocationApprovalResponse>>(
    `${BASE}/submitLocationAllocationApproval`,
    body,
  );
}

export async function withdrawLocationAllocationApprovalApi(
  body: WithdrawLocationAllocationApprovalRequest,
) {
  return requestClient.post<ApiResponse<WithdrawLocationAllocationApprovalResponse>>(
    `${BASE}/withdrawLocationAllocationApproval`,
    body,
  );
}

export async function agreeLocationAllocationApi(body: AgreeLocationAllocationRequest) {
  return requestClient.post<ApiResponse<{ success?: boolean }>>(
    `${BASE}/agreeLocationAllocation`,
    body,
  );
}

export async function rejectLocationAllocationApi(body: RejectLocationAllocationRequest) {
  return requestClient.post<ApiResponse<{ success?: boolean }>>(
    `${BASE}/rejectLocationAllocation`,
    body,
  );
}

export async function removeLocationAllocationApi(body: RemoveLocationAllocationRequest) {
  return requestClient.post<ApiResponse<{ success?: boolean }>>(
    `${BASE}/removeLocationAllocation`,
    body,
  );
}

export async function pageProductsForLocationAllocationApi(
  body: PageProductsForLocationAllocationRequest,
) {
  return requestClient.post<ApiResponse<PageProductsForLocationAllocationResponse>>(
    `${BASE}/pageProductsForLocationAllocation`,
    body,
  );
}

export function mapLocationAllocationInitOptionsToApiItems(
  list?: LocationAllocationOptionDto[],
): ApiOptionItem[] {
  return (list ?? []).map((o) => ({
    label: String(o.label ?? ''),
    value: String(o.value ?? ''),
  }));
}

/** init 药库下拉 → 侧栏 cabinet 行（含「全部库房」）。 */
export function mapLocationAllocationInitToCabinetRows(
  list?: LocationAllocationOptionDto[],
): Record<string, unknown>[] {
  const rows = mapLocationOptionsToCabinetRows(
    (list ?? []).map((o) => ({ value: o.value, label: o.label })),
    INV_ALL_WAREHOUSES_LABEL,
  );
  return prependAllLocationsCabinetOption(rows, INV_ALL_WAREHOUSES_LABEL);
}

/** 列表行 → 侧栏卡片队列字段。 */
export function mapLocationAllocationListRowToQueueCard(r: {
  allocateQuantitySum?: number;
  applicantName?: string;
  approverName?: string;
  busNo?: string;
  purposeLocationName?: string;
  statusEnum?: number | string;
  statusEnumText?: string;
  [key: string]: unknown;
}): Record<string, unknown> {
  const st = normalizeStocktakeStatusSort(r.statusEnum);
  return {
    ...r,
    supplyBusNo: r.busNo,
    statusEnum_enumText: r.statusEnumText ?? stocktakeStatusLabel(st),
    applicantId_dictText: r.applicantName ?? '',
    approverId_dictText: r.approverName ?? '',
    purposeLocationId_dictText: r.purposeLocationName ?? '',
    totalPrice: r.allocateQuantitySum,
  };
}

/** 工作站左侧列表：purposeLocationId=0 表示全部；日期在前端筛。 */
export async function pageWarehouseLocationAllocationWorkbenchListApi(params?: {
  purposeLocationId?: number | string;
  locationStoreId?: number | string;
  purposeLocationStoreId?: number | string;
  keyword?: string;
  applyTimeBegin?: string;
  applyTimeEnd?: string;
  pageNo?: number;
  pageSize?: number;
}): Promise<{ records: Record<string, unknown>[]; total: number }> {
  const unifiedStore =
    resolveOptionalWorkbenchLocationStoreId(params?.locationStoreId) ??
    resolveOptionalWorkbenchLocationStoreId(params?.purposeLocationStoreId);
  const res = await pageLocationAllocationsApi({
    locationStoreId: unifiedStore,
    purposeLocationStoreId: unifiedStore,
    purposeLocationId: resolveWorkbenchListPurposeLocationId(params?.purposeLocationId),
    pageNo: params?.pageNo ?? 1,
    pageSize: params?.pageSize ?? 200,
  });
  const { content, totalCount } = parsePagedRowsFromApiData<LocationAllocationListRowDto>(
    res.data,
  );
  const dateFiltered = filterWorkbenchListRowsByDateRange(
    content,
    params?.applyTimeBegin,
    params?.applyTimeEnd,
  );
  const records = filterWorkbenchListRowsByKeyword(
    dateFiltered.map((r) => mapLocationAllocationListRowToQueueCard(r)),
    params?.keyword,
  ) as Record<string, unknown>[];
  const filtered = (params?.applyTimeBegin && params?.applyTimeEnd) || params?.keyword?.trim();
  return { records, total: filtered ? records.length : totalCount };
}