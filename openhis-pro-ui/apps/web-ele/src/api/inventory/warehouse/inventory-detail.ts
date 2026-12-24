/**
 * 药库库存明细 — 现库 IF-01/02/03/06/08/09；备份 IF-04/05/07/11。
 * {@code POST /api/app/inventoryWarehouseInventoryDetail/{methodName}}
 */
import type { ApiResponse } from '#/types/api-response';
import type { ExcelExportColumnPayload } from '#/utils/export/build-excel-export-columns';

import { requestClient } from '#/api/request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

const BASE = '/inventoryWarehouseInventoryDetail';

/** zxplat-core OptionDto，与 IF-01 一致。 */
export interface OptionDto {
  value?: string;
  label?: string;
  /** 拼音检索码（供应商等 filterable 下拉） */
  pyStr?: string;
  /** 五笔检索码 */
  wbStr?: string;
}

/** IF-INV-DTL-01 入参（当前无业务字段）。 */
export type LoadInventoryDetailFormInitRequest = Record<string, never>;

/** IF-INV-DTL-01 出参。 */
export interface LoadInventoryDetailFormInitResponse {
  chrgitmLvOptions?: OptionDto[];
  inventoryStatusOptions?: OptionDto[];
  medicationCategoryOptions?: OptionDto[];
  deviceCategoryOptions?: OptionDto[];
  /** inventory_range 术语：2=数量等于0，3=数量大于0 */
  inventoryRangeOptions?: OptionDto[];
  warehouseOptions?: OptionDto[];
  supplierOptions?: OptionDto[];
  /** 系统设置：效期预警天数 */
  expireWarningDays?: number;
  /** 系统设置：库存预警包装单位阈值 */
  minPackageQuantityWarning?: number;
}

export const INVENTORY_WARNING_MODE_EXPIRE = 'expire' as const;
export const INVENTORY_WARNING_MODE_LOW_STOCK = 'lowStock' as const;
export type InventoryWarningMode =
  | typeof INVENTORY_WARNING_MODE_EXPIRE
  | typeof INVENTORY_WARNING_MODE_LOW_STOCK;

/** 项目类型：药品定义表。 */
export const INVENTORY_DETAIL_ITEM_TABLE_MEDICATION = 'med_medication_definition' as const;
/** 项目类型：耗材定义表。 */
export const INVENTORY_DETAIL_ITEM_TABLE_DEVICE = 'adm_device_definition' as const;
export type InventoryDetailItemTable =
  | typeof INVENTORY_DETAIL_ITEM_TABLE_DEVICE
  | typeof INVENTORY_DETAIL_ITEM_TABLE_MEDICATION;

/** IF-INV-DTL-02 分页入参。 */
export interface PageInventoryDetailCurrentRequest {
  pageNo: number;
  pageSize: number;
  keyword?: string;
  /** 项目类型：药品/耗材定义表名；空=全部 */
  itemTable?: InventoryDetailItemTable | string;
  medicationCategoryCodes?: string[];
  deviceCategoryCodes?: string[];
  warehouseIds?: string[];
  /** 货位主键多选；仅收窄有货位的库存行 */
  locationStoreIds?: string[];
  supplierIds?: string[];
  chrgitmLvList?: number[];
  /** 重点药类型（四旗 KeyDrugType code）；仅收窄药品行 */
  keyDrugType?: string;
  /** 药品性质（NARCOTIC/PSYCH_ONE/PSYCH_TWO）；与重点药类型分框 */
  medicinePropertyCode?: string;
  zeroStockOnly?: boolean;
  expireWithinDays?: number;
  inventoryStatusEnums?: string[];
  warningMode?: InventoryWarningMode;
}

/**
 * IF-INV-DTL-02 行 DTO。
 * 事实字段 + 服务端拼装的少量展示串/Label；价格口径均为包装单位。
 */
export interface InventoryDetailListRowDto {
  id?: string;
  itemTable?: string;
  itemId?: string;
  chargeItemDefinitionId?: string;
  productBusNo?: string;
  name?: string;
  merchandiseName?: string;
  totalVolume?: string;
  manufacturer?: string;
  approvalNumber?: string;
  ybNo?: string;
  traceNo?: string;
  pyStr?: string;
  wbStr?: string;
  lotNumber?: string;
  warehouseId?: string;
  warehouseName?: string;
  /** 货位主键；无货位库房为空 */
  locationStoreId?: string;
  /** 货位名称；无货位时为空 */
  locationStoreName?: string;
  supplierId?: string;
  supplierName?: string;
  productionDate?: string;
  expirationDate?: string;
  remainingDays?: number | null;
  /** 供应状态码 */
  inventoryStatusEnum?: string;
  inventoryStatusLabel?: string;
  chrgitmLv?: number | null;
  chrgitmLvLabel?: string;
  medicationCategoryCode?: string;
  deviceCategoryCode?: string;
  categoryLabel?: string;
  doseFormCode?: string;
  doseFormLabel?: string;
  packageUnitCode?: string;
  packageUnitName?: string;
  splitUnitName?: string;
  /** 1 包装 = ratio 拆零 */
  packageUnitRatio?: number | string | null;
  /** 包装拆零比例展示，如 1盒/36片（服务端拼装；非临床 1片x100） */
  packageSplitRatioText?: string | null;
  packageStockText?: string;
  splitStockText?: string;
  /** 批号进价（元/包装单位） */
  lotCostPrice?: number | string | null;
  /** 批号售价（元/包装单位） */
  lotSalePrice?: number | string | null;
  lineCostTotal?: number | string | null;
  linePriceTotal?: number | string | null;
}

export interface RetireInventoryItemsRequest {
  inventoryItemIds: string[];
}

export interface RetireInventoryItemsResponse {
  affectedRows?: number;
}

export type ResumeInventoryItemsRequest = RetireInventoryItemsRequest;
export type ResumeInventoryItemsResponse = RetireInventoryItemsResponse;

export interface PageInventoryDetailCurrentResponse {
  content?: InventoryDetailListRowDto[];
  totalCount?: number | string;
  pageNo?: number;
  pageSize?: number;
}

export interface PageInventoryDetailCurrentResult {
  rows: InventoryDetailListRowDto[];
  totalElements: number;
  pageNo?: number;
  pageSize?: number;
}

export interface SumInventoryDetailCurrentRequest {
  keyword?: string;
  /** 项目类型：药品/耗材定义表名；空=全部 */
  itemTable?: InventoryDetailItemTable | string;
  medicationCategoryCodes?: string[];
  deviceCategoryCodes?: string[];
  warehouseIds?: string[];
  /** 货位主键多选；仅收窄有货位的库存行 */
  locationStoreIds?: string[];
  supplierIds?: string[];
  chrgitmLvList?: number[];
  /** 重点药类型（四旗 KeyDrugType code）；仅收窄药品行 */
  keyDrugType?: string;
  /** 药品性质（NARCOTIC/PSYCH_ONE/PSYCH_TWO）；与重点药类型分框 */
  medicinePropertyCode?: string;
  zeroStockOnly?: boolean;
  expireWithinDays?: number;
  inventoryStatusEnums?: string[];
  warningMode?: InventoryWarningMode;
}

export interface SumInventoryDetailCurrentResponse {
  sumLineCostTotal?: number | string | null;
  sumLinePriceTotal?: number | string | null;
  truncated?: boolean;
}

export interface ExportInventoryDetailCurrentRequest extends SumInventoryDetailCurrentRequest {
  /** 页面可见列 → 后端 Excel 列裁剪 */
  exportColumns?: ExcelExportColumnPayload[];
}

export interface ExportInventoryDetailCurrentResponse {
  fileName?: string;
  contentType?: string;
  /** Jackson 序列化 byte[] 为 base64 字符串 */
  body?: string;
  exportedRowCount?: number;
  truncated?: boolean;
}

/** 备份分页/汇总/导出行与现库列表 DTO 同构（冻结列 + 展示 enrich）。 */
export type InventoryDetailBackupListRowDto = InventoryDetailListRowDto;

/** 备份分页入参：在现库筛选基础上增加可选 backupBusNo（未传则后端解析当天最新批次）。 */
export interface PageInventoryDetailBackupRequest extends PageInventoryDetailCurrentRequest {
  backupBusNo?: string;
}

export interface PageInventoryDetailBackupResponse {
  content?: InventoryDetailBackupListRowDto[];
  totalCount?: number | string;
  pageNo?: number;
  pageSize?: number;
}

export interface PageInventoryDetailBackupResult {
  rows: InventoryDetailBackupListRowDto[];
  totalElements: number;
  pageNo?: number;
  pageSize?: number;
}

export interface SumInventoryDetailBackupRequest extends SumInventoryDetailCurrentRequest {
  backupBusNo?: string;
}

export type SumInventoryDetailBackupResponse = SumInventoryDetailCurrentResponse;

export interface ExportInventoryDetailBackupRequest extends SumInventoryDetailBackupRequest {
  /** 页面可见列 → 后端 Excel 列裁剪 */
  exportColumns?: ExcelExportColumnPayload[];
}

export type ExportInventoryDetailBackupResponse = ExportInventoryDetailCurrentResponse;

export type ListInventoryDetailBackupBusNoRequest = Record<string, never>;

export interface ListInventoryDetailBackupBusNoResponse {
  backupBusNoList?: string[];
}

/** IF-INV-DTL-12 工作台预警摘要 */
export type LoadInventoryWarningWorkbenchSummaryRequest = Record<string, never>;

export interface LoadInventoryWarningWorkbenchSummaryResponse {
  visible?: boolean;
  expireWarningCount?: number;
  lowStockWarningCount?: number;
  expireWarningDays?: number;
  minPackageQuantityWarning?: number;
}

export async function loadInventoryDetailFormInitApi(body?: LoadInventoryDetailFormInitRequest) {
  const res = await requestClient.post<ApiResponse<LoadInventoryDetailFormInitResponse>>(
    `${BASE}/loadInventoryDetailFormInit`,
    body ?? {},
  );
  return res.data;
}

export async function loadInventoryWarningWorkbenchSummaryApi(
  body?: LoadInventoryWarningWorkbenchSummaryRequest,
) {
  const res = await requestClient.post<ApiResponse<LoadInventoryWarningWorkbenchSummaryResponse>>(
    `${BASE}/loadInventoryWarningWorkbenchSummary`,
    body ?? {},
  );
  return res.data;
}

export async function pageInventoryDetailCurrentApi(
  body: PageInventoryDetailCurrentRequest,
): Promise<PageInventoryDetailCurrentResult> {
  const res = await requestClient.post<ApiResponse<PageInventoryDetailCurrentResponse>>(
    `${BASE}/pageInventoryDetailCurrent`,
    body,
  );
  const { content, totalCount, pageNo, pageSize } =
    parsePagedRowsFromApiData<InventoryDetailListRowDto>(res.data);
  return {
    rows: content,
    totalElements: totalCount,
    pageNo,
    pageSize,
  };
}

export async function sumInventoryDetailCurrentApi(body: SumInventoryDetailCurrentRequest) {
  const res = await requestClient.post<ApiResponse<SumInventoryDetailCurrentResponse>>(
    `${BASE}/sumInventoryDetailCurrent`,
    body,
  );
  return res.data;
}

export async function exportInventoryDetailCurrentApi(body: ExportInventoryDetailCurrentRequest) {
  const res = await requestClient.post<ApiResponse<ExportInventoryDetailCurrentResponse>>(
    `${BASE}/exportInventoryDetailCurrent`,
    body,
  );
  return res.data;
}

export async function retireInventoryItemsApi(body: RetireInventoryItemsRequest) {
  const res = await requestClient.post<ApiResponse<RetireInventoryItemsResponse>>(
    `${BASE}/retireInventoryItems`,
    body,
  );
  return res.data;
}

export async function resumeInventoryItemsApi(body: ResumeInventoryItemsRequest) {
  const res = await requestClient.post<ApiResponse<ResumeInventoryItemsResponse>>(
    `${BASE}/resumeInventoryItems`,
    body,
  );
  return res.data;
}

export async function pageInventoryDetailBackupApi(
  body: PageInventoryDetailBackupRequest,
): Promise<PageInventoryDetailBackupResult> {
  const res = await requestClient.post<ApiResponse<PageInventoryDetailBackupResponse>>(
    `${BASE}/pageInventoryDetailBackup`,
    body,
  );
  const { content, totalCount, pageNo, pageSize } =
    parsePagedRowsFromApiData<InventoryDetailBackupListRowDto>(res.data);
  return {
    rows: content,
    totalElements: totalCount,
    pageNo,
    pageSize,
  };
}

export async function sumInventoryDetailBackupApi(body: SumInventoryDetailBackupRequest) {
  const res = await requestClient.post<ApiResponse<SumInventoryDetailBackupResponse>>(
    `${BASE}/sumInventoryDetailBackup`,
    body,
  );
  return res.data;
}

export async function exportInventoryDetailBackupApi(body: ExportInventoryDetailBackupRequest) {
  const res = await requestClient.post<ApiResponse<ExportInventoryDetailBackupResponse>>(
    `${BASE}/exportInventoryDetailBackup`,
    body,
  );
  return res.data;
}

export async function listInventoryDetailBackupBusNoApi(
  body?: ListInventoryDetailBackupBusNoRequest,
) {
  const res = await requestClient.post<ApiResponse<ListInventoryDetailBackupBusNoResponse>>(
    `${BASE}/listInventoryDetailBackupBusNo`,
    body ?? {},
  );
  return res.data;
}

/** 现库行本库仍在库追溯码查询入参 */
export interface ListInStockTraceNumbersByInventoryItemRequest {
  /** 本库查询必填；hospitalWide 浏览可空 */
  locationId?: string;
  itemId: string;
  /** 本库/库取必填；hospitalWide 按药品全批浏览时忽略 */
  lotNumber?: string;
  itemTable?: string;
  /** 发药库取：本库无码时才回落全院同品同批在院码；本库有码则只用本库 */
  hospitalWideFallbackWhenEmpty?: boolean;
  /**
   * 按药品查全院在院码（含全部批号；扫码弹窗「药品→批号→码」）。
   * 为 true 时优先于 hospitalWideFallbackWhenEmpty。
   */
  hospitalWide?: boolean;
}

export interface InventoryItemTraceNumberRowDto {
  traceNo?: string;
  /** 批号（主档；全院按药品浏览时供按批分组） */
  lotNumber?: string;
  /** 本库净拆零量（本库查询）；全院浏览可空 */
  locationNetSplitQuantity?: number | string;
  /** 主档拆零剩余量（单位见 splitUnitCode） */
  remainingSplitQuantity?: number | string;
  /** 拆零单位编码（药典） */
  splitUnitCode?: string;
  /** 拆零单位展示名 */
  splitUnitCodeLabel?: string;
  traceUnitCode?: string;
  /** 追溯码单位展示名 */
  traceUnitCodeLabel?: string;
  /** 主档贴码比例快照（1 码对应拆零量） */
  traceUnitRatio?: number | string;
  inHospitalStatusEnum?: string;
  inHospitalStatusLabel?: string;
}

export interface ListInStockTraceNumbersByInventoryItemResponse {
  locationId?: string;
  itemId?: string;
  lotNumber?: string;
  items?: InventoryItemTraceNumberRowDto[];
}

/** 查询指定库存行在本库仍在库的追溯码列表 */
export async function listInStockTraceNumbersByInventoryItemApi(
  body: ListInStockTraceNumbersByInventoryItemRequest,
) {
  const res = await requestClient.post<ApiResponse<ListInStockTraceNumbersByInventoryItemResponse>>(
    `${BASE}/listInStockTraceNumbersByInventoryItem`,
    body,
  );
  return res.data ?? { items: [] };
}

/** 批量判定主表品批是否已有追溯码（有码批/无码批） */
export interface BatchExistsTraceMasterByItemLotKey {
  itemId: string;
  lotNumber: string;
  itemTable?: string;
}

export interface BatchExistsTraceMasterByItemLotRequest {
  keys: BatchExistsTraceMasterByItemLotKey[];
}

export interface BatchExistsTraceMasterByItemLotRow {
  itemId?: string;
  lotNumber?: string;
  itemTable?: string;
  lotHasTraceMaster?: boolean;
}

export interface BatchExistsTraceMasterByItemLotResponse {
  items?: BatchExistsTraceMasterByItemLotRow[];
}

/** 批量查询品批是否已有主档追溯码 */
export async function batchExistsTraceMasterByItemLotApi(
  body: BatchExistsTraceMasterByItemLotRequest,
) {
  const res = await requestClient.post<ApiResponse<BatchExistsTraceMasterByItemLotResponse>>(
    `${BASE}/batchExistsTraceMasterByItemLot`,
    body,
  );
  return res.data ?? { items: [] };
}

/** 单价 + 包装单位名展示 */
export function fmtPackageUnitPrice(
  price?: number | string | null,
  unitName?: string | null,
): string {
  if (price === null || price === undefined || price === '') {
    return '—';
  }
  const unit = unitName?.trim();
  return unit ? `${price}元/${unit}` : String(price);
}
