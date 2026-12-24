<script setup lang="ts">
import type {
  ChargeQueueRowDto,
  PendingChargeItemRowDto,
} from '#/api/outpatient-charge/outpatient-charge.types';
import type { NurseStationTreatmentLineDto } from '#/api/outpatient-nurse-station/outpatient-nurse-station.types';
import type { ServiceApplyKind } from '#/views/outpatient/doctor-station/service-apply/service-apply.types';

import { computed, onMounted, reactive, ref, watch } from 'vue';

import { useUserStore } from '@zxplat/stores';

import { useDebounceFn } from '@vueuse/core';
import { ElDatePicker, ElMessage, ElPagination } from 'element-plus';

import {
  httpLoadPendingChargeItems,
  httpPageOutpatientChargeQueue,
} from '#/api/outpatient-charge/outpatient-charge.http';
import { usePrintClientWarmup } from '#/composables/use-print-client-warmup';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { buildDefaultDateRangeShortcuts } from '#/utils/format/date-picker-shortcuts';
import {
  getDateRangeQuick,
  getLocalDayRangeDateTimeStrings,
} from '#/utils/format/date-range-quick';
import { formatMoneyYuanWithSymbol } from '#/utils/format/money-scale';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  SERVICE_CATEGORY_PROOF,
  SERVICE_CATEGORY_TEST,
  SERVICE_CATEGORY_TREATMENT,
} from '#/utils/print/constants/service-request-category-codes';
import {
  isBloodCollectionFeePrintItem,
  isVenousBloodCollectionPrintItem,
} from '#/utils/print/nurse-station-print-targets';
import { printServiceApplyFromNurseTreatmentLines } from '#/utils/print/print-service-apply';
import { GUIDANCE_PRINT_ROW_SELECT_ENABLED } from '#/views/outpatient/guidance/constants/guidance-print-row-select.config';
import { OUTPATIENT_NURSE_SERVICE_APPLY_PRINT_ENABLED } from '#/views/outpatient/nurse-station/constants/nurse-print-apply.config';
import { HERBAL_MEDICATION_CATEGORY_CODE } from '#/views/outpatient/doctor-station/advice/services/advice-tab.constants';
import { SERVICE_APPLY_KIND_LABEL } from '#/views/outpatient/doctor-station/service-apply/service-apply.constants';

import './guidance.css';

defineOptions({
  name: 'OutpatientGuidance',
});

usePrintClientWarmup();

const QUEUE_TAB = {
  ALL: 'ALL',
  PENDING: 'PENDING',
  SETTLED: 'SETTLED',
} as const;

/** 开立内容 Tab：默认全部；查询条件含检查/检验/治疗/西药/耗材 */
type OrderTabCode = 'all' | 'device' | 'exam' | 'lab' | 'treatment' | 'western';

const QUEUE_TAB_OPTIONS: Array<{ label: string; value: string }> = [
  { label: '全部', value: QUEUE_TAB.ALL },
  { label: '待收费', value: QUEUE_TAB.PENDING },
  { label: '已结算', value: QUEUE_TAB.SETTLED },
];

const ORDER_TAB_OPTIONS: Array<{ code: OrderTabCode; label: string }> = [
  { code: 'all', label: '全部' },
  { code: 'exam', label: '检查' },
  { code: 'lab', label: '检验' },
  { code: 'treatment', label: '治疗' },
  { code: 'western', label: '西药' },
  { code: 'device', label: '耗材' },
];

const APPLY_KIND_ORDER: ServiceApplyKind[] = ['exam', 'lab', 'treatment'];

const userStore = useUserStore();

const keyword = ref('');
const queueTabCode = ref<string>(QUEUE_TAB.SETTLED);
const dateRange = ref<[string, string] | null>(getDateRangeQuick({ strategy: 'calendar-day' }));
const dateRangeShortcuts = buildDefaultDateRangeShortcuts();
const queuePager = reactive({
  pageNo: 1,
  pageSize: 20,
});
const queueRecords = ref<ChargeQueueRowDto[]>([]);
const queueTotal = ref(0);
const queueLoading = ref(false);

const selectedEncounterId = ref('');
const sheetLoading = ref(false);
const printSubmitting = ref(false);
const printingKind = ref<null | ServiceApplyKind | 'all' | 'selected'>(null);
/** 收费明细，与收费页 loadPendingChargeItems 同一份列表 */
const chargeItems = ref<PendingChargeItemRowDto[]>([]);
/** 开立内容默认全部 */
const activeOrderTab = ref<OrderTabCode>('all');
/**
 * 开立表勾选行（rowKey）。供「只打印已勾选」使用；原有打印按钮仍打默认全量。
 * 仅 GUIDANCE_PRINT_ROW_SELECT_ENABLED 院点使用。
 */
const selectedOrderRowKeys = ref<string[]>([]);

/** 勾选列：仅开启行选且本页可打申请单时展示 */
const showOrderRowSelect = computed(
  () => GUIDANCE_PRINT_ROW_SELECT_ENABLED && OUTPATIENT_NURSE_SERVICE_APPLY_PRINT_ENABLED,
);

type GuidanceOrderCategory = Exclude<OrderTabCode, 'all'> | 'other';

interface GuidanceOrderRow {
  category: GuidanceOrderCategory;
  categoryLabel: string;
  detailText: string;
  feeText: string;
  itemName: string;
  /** 与申请单打印行 requestId 对齐（serviceId 优先，否则 chargeItemId） */
  printRequestId: string;
  quantityText: string;
  rowKey: string;
  statusClass: string;
  statusText: string;
  usageText: string;
}

const currentQueueRow = computed(
  () => queueRecords.value.find((row) => row.encounterId === selectedEncounterId.value) ?? null,
);

const genderText = computed(() => chargeQueueGenderDisplay(currentQueueRow.value));

const patientInitial = computed(() => {
  const name = String(currentQueueRow.value?.patientName ?? '').trim();
  return name ? name.slice(0, 1) : '患';
});

const isSettledSelected = computed(
  () => currentQueueRow.value?.queueLabelCode === QUEUE_TAB.SETTLED,
);

const statusLabel = computed(() => (isSettledSelected.value ? '已结算' : '待收费'));

const hospitalName = computed(() => resolvePrintHospitalName() || '门诊导诊');

const orderRows = computed(() => chargeItems.value.map(mapChargeItemToOrderRow));

const orderTabCounts = computed<Record<OrderTabCode, number>>(() => ({
  all: orderRows.value.length,
  exam: orderRows.value.filter((row) => row.category === 'exam').length,
  lab: orderRows.value.filter((row) => row.category === 'lab').length,
  treatment: orderRows.value.filter((row) => row.category === 'treatment').length,
  western: orderRows.value.filter((row) => row.category === 'western').length,
  device: orderRows.value.filter((row) => row.category === 'device').length,
}));

const displayedOrderRows = computed<GuidanceOrderRow[]>(() => {
  if (activeOrderTab.value === 'all') {
    return orderRows.value;
  }
  return orderRows.value.filter((row) => row.category === activeOrderTab.value);
});

/** 与开立列表同一批收费明细；检查/检验/治疗有未退费行，对应打印按钮就可点 */
const printLines = computed(() => chargeItemsToPrintLines(chargeItems.value));

/**
 * 绑定耗材附属行：无执行科室，打印检验单时并入同执行科室那张纸（不单独成单）。
 */
const printCompanionDeviceLines = computed(() =>
  chargeItemsToDeviceCompanionPrintLines(chargeItems.value),
);

const printableExamCount = computed(
  () => printLinesOfKind(printLines.value, 'exam').length,
);
const printableLabCount = computed(
  () => printLinesOfKind(printLines.value, 'lab').length,
);
const printableTreatmentCount = computed(
  () => printLinesOfKind(printLines.value, 'treatment').length,
);

const printableItemTotal = computed(
  () => printableExamCount.value + printableLabCount.value + printableTreatmentCount.value,
);

const canPrintAny = computed(
  () =>
    Boolean(selectedEncounterId.value) && printableItemTotal.value > 0 && !printSubmitting.value,
);

const canPrintExam = computed(() => printableExamCount.value > 0 && !printSubmitting.value);
const canPrintLab = computed(() => printableLabCount.value > 0 && !printSubmitting.value);
const canPrintTreatment = computed(
  () => printableTreatmentCount.value > 0 && !printSubmitting.value,
);

/** 「只打印已勾选」：勾选里至少有一条可打的检查/检验/治疗申请单行 */
const canPrintSelected = computed(() => {
  if (!showOrderRowSelect.value || printSubmitting.value) {
    return false;
  }
  if (selectedOrderRowKeys.value.length === 0) {
    return false;
  }
  return APPLY_KIND_ORDER.some(
    (kind) => resolveSelectedPrintServiceLinesForKind(kind).length > 0,
  );
});

/** 当前 Tab 可见行是否全部勾选（仅勾选列开启时用于表头全选） */
const allDisplayedOrderRowsSelected = computed(() => {
  const rows = displayedOrderRows.value;
  if (rows.length === 0) {
    return false;
  }
  const selected = new Set(selectedOrderRowKeys.value);
  return rows.every((row) => selected.has(row.rowKey));
});

/** 当前 Tab 可见行是否部分勾选（表头半选态） */
const someDisplayedOrderRowsSelected = computed(() => {
  const rows = displayedOrderRows.value;
  if (rows.length === 0) {
    return false;
  }
  const selected = new Set(selectedOrderRowKeys.value);
  const hit = rows.filter((row) => selected.has(row.rowKey)).length;
  return hit > 0 && hit < rows.length;
});

function chargeQueueGenderDisplay(row: ChargeQueueRowDto | null | undefined): string {
  if (!row) return '—';
  const text = (row.genderEnumText ?? '').trim();
  if (text) return text;
  const code = (row.genderCode ?? '').trim();
  return code || '—';
}

function resolveEncounterIdForApi(raw: string): string {
  return preserveApiIdForRequest(raw) ?? '';
}

function resolveStatusClass(statusText: string): string {
  const text = statusText.trim();
  if (!text) return 'run';
  if (/已|完成|出报告/.test(text)) return 'ok';
  if (/待|未/.test(text)) return 'wait';
  return 'run';
}

function formatFee(value: null | number | string | undefined): string {
  if (value === null || value === undefined || String(value).trim() === '') {
    return '—';
  }
  return formatMoneyYuanWithSymbol(value);
}

/** 收费目录分类 → 导诊 Tab。对不上检查/检验/治疗/西药/耗材的行仍留在「全部」。 */
function resolveChargeItemCategory(item: PendingChargeItemRowDto): {
  category: GuidanceOrderCategory;
  categoryLabel: string;
} {
  const display = String(item.chargeCategoryDisplay ?? '').trim();
  const code = String(item.chargeCategoryCode ?? '').trim();
  const table = String(item.serviceTable ?? '').trim().toLowerCase();
  if (display.includes('检查') || code === '23') {
    return { category: 'exam', categoryLabel: display || '检查' };
  }
  if (display.includes('检验') || code === '22') {
    return { category: 'lab', categoryLabel: display || '检验' };
  }
  if (display.includes('治疗') || code === '21') {
    return { category: 'treatment', categoryLabel: display || '治疗' };
  }
  if (display.includes('耗材') || table.includes('device')) {
    return { category: 'device', categoryLabel: display || '耗材' };
  }
  if (
    display.includes('草药') ||
    display.includes('饮片') ||
    (table.includes('medication') && code === HERBAL_MEDICATION_CATEGORY_CODE)
  ) {
    return { category: 'other', categoryLabel: display || '中草药' };
  }
  if (
    display.includes('西药') ||
    display.includes('中成药') ||
    table.includes('medication')
  ) {
    return { category: 'western', categoryLabel: display || '西药' };
  }
  return { category: 'other', categoryLabel: display || '其他' };
}

const APPLY_KIND_CATEGORY_CODE: Record<ServiceApplyKind, string> = {
  exam: SERVICE_CATEGORY_TEST,
  lab: SERVICE_CATEGORY_PROOF,
  treatment: SERVICE_CATEGORY_TREATMENT,
};

function isRefundedChargeItem(item: PendingChargeItemRowDto): boolean {
  const code = String(item.statusCode ?? '').trim().toUpperCase();
  return code === 'REFUNDED' || code === 'REFUNDING';
}

function isApplyKindCategory(category: GuidanceOrderCategory): category is ServiceApplyKind {
  return category === 'exam' || category === 'lab' || category === 'treatment';
}

function printLinesOfKind(
  lines: NurseStationTreatmentLineDto[],
  kind: ServiceApplyKind,
): NurseStationTreatmentLineDto[] {
  return lines.filter((line) => {
    if (!line.requestId) {
      return false;
    }
    if (isVenousBloodCollectionPrintItem(line.itemName)) {
      return kind === 'lab';
    }
    return line.serviceCategoryCode === APPLY_KIND_CATEGORY_CODE[kind];
  });
}

/** 勾选行 → 打印 requestId 集合；未勾选返回空 */
function resolveSelectedPrintRequestIds(): Set<string> {
  if (!showOrderRowSelect.value || selectedOrderRowKeys.value.length === 0) {
    return new Set();
  }
  const selectedKeys = new Set(selectedOrderRowKeys.value);
  const ids = new Set<string>();
  // 从开立行取与打印行对齐的 requestId
  for (const row of orderRows.value) {
    if (!selectedKeys.has(row.rowKey)) {
      continue;
    }
    const requestId = row.printRequestId.trim();
    if (requestId) {
      ids.add(requestId);
    }
  }
  return ids;
}

/** 「只打印已勾选」：本类目中勾选且可打的申请单行 */
function resolveSelectedPrintServiceLinesForKind(
  kind: ServiceApplyKind,
): NurseStationTreatmentLineDto[] {
  const selectedIds = resolveSelectedPrintRequestIds();
  if (selectedIds.size === 0) {
    return [];
  }
  // 只保留勾选且属于本类目的打印行
  return printLinesOfKind(printLines.value, kind).filter((line) =>
    selectedIds.has(String(line.requestId ?? '').trim()),
  );
}

/**
 * 「只打印已勾选」的检验附属耗材：勾了耗材则只带勾选耗材；
 * 只勾了检验项时仍并入默认绑定耗材，避免申请单缺附属项。
 */
function resolveSelectedPrintCompanionDeviceLines(
  hasSelectedLabLines: boolean,
): NurseStationTreatmentLineDto[] {
  const allCompanions = printCompanionDeviceLines.value;
  const selectedIds = resolveSelectedPrintRequestIds();
  if (selectedIds.size === 0 || !hasSelectedLabLines) {
    return [];
  }
  // 勾选里含耗材 → 只打勾选的附属行
  const selectedCompanions = allCompanions.filter((line) =>
    selectedIds.has(String(line.requestId ?? '').trim()),
  );
  if (selectedCompanions.length > 0) {
    return selectedCompanions;
  }
  return allCompanions;
}

/** 某开立行是否已勾选 */
function isOrderRowSelected(rowKey: string): boolean {
  return selectedOrderRowKeys.value.includes(rowKey);
}

/** 切换单行勾选 */
function toggleOrderRowSelect(rowKey: string) {
  const next = new Set(selectedOrderRowKeys.value);
  if (next.has(rowKey)) {
    next.delete(rowKey);
  } else {
    next.add(rowKey);
  }
  selectedOrderRowKeys.value = [...next];
}

/** 点击行切换勾选（勾选列开启时）；避免点复选框时触发两次 */
function handleOrderRowClick(row: GuidanceOrderRow, event: MouseEvent) {
  if (!showOrderRowSelect.value) {
    return;
  }
  const target = event.target as HTMLElement | null;
  if (target?.closest('input[type="checkbox"]')) {
    return;
  }
  toggleOrderRowSelect(row.rowKey);
}

/** 表头全选/取消：仅作用于当前 Tab 可见行 */
function toggleSelectAllDisplayedOrderRows() {
  const rows = displayedOrderRows.value;
  if (rows.length === 0) {
    return;
  }
  const next = new Set(selectedOrderRowKeys.value);
  if (allDisplayedOrderRowsSelected.value) {
    // 取消当前 Tab 可见行的勾选
    for (const row of rows) {
      next.delete(row.rowKey);
    }
  } else {
    // 勾选当前 Tab 全部可见行
    for (const row of rows) {
      next.add(row.rowKey);
    }
  }
  selectedOrderRowKeys.value = [...next];
}

/** 换患者或刷新开立时清空勾选 */
function clearOrderRowSelection() {
  selectedOrderRowKeys.value = [];
}

/**
 * 导诊申请单合单号：优先收费行 prescription_no（AR），CI busNo 仅兜底。
 *
 * @param item 待收/已结收费行
 * @return AR 申请单号；非申请单空
 */
function resolveGuidanceApplyPrescriptionNo(
  item: PendingChargeItemRowDto,
): string | undefined {
  const fromSnap = String(item.prescriptionNo ?? '').trim();
  if (fromSnap.startsWith('AR')) {
    return fromSnap;
  }
  const fromBusNo = String(item.busNo ?? '').trim();
  if (fromBusNo.startsWith('AR')) {
    return fromBusNo;
  }
  return undefined;
}

/**
 * 开立列表里归到检查/检验/治疗、且未退费的收费行 → 申请单打印行。
 * 按类目+执行科室合单；院点检查另按 AR 合打（CT↔DR）；采血费并入检验单。
 */
function chargeItemsToPrintLines(items: PendingChargeItemRowDto[]): NurseStationTreatmentLineDto[] {
  const lines: NurseStationTreatmentLineDto[] = [];
  for (const item of items) {
    const mapped = resolveChargeItemCategory(item);
    const itemName = String(item.itemName ?? '').trim();
    let printCategory = mapped.category;
    if (isVenousBloodCollectionPrintItem(itemName)) {
      printCategory = 'lab';
    }
    // 采血费（按名或目录号）强制归检验，后续与同执行科室检验项合单
    if (isGuidanceBloodCollectionFeeItem(item)) {
      printCategory = 'lab';
    }
    if (!isApplyKindCategory(printCategory)) {
      continue;
    }
    if (isRefundedChargeItem(item)) {
      continue;
    }
    const requestId =
      String(item.serviceId ?? '').trim() || String(item.chargeItemId ?? '').trim();
    if (!requestId) {
      continue;
    }
    // 合单号优先收费行 prescription_no（AR）；busNo 是 CI 流水，仅历史兜底
    const prescriptionNo = resolveGuidanceApplyPrescriptionNo(item);
    const performOrgId = String(item.performOrgId ?? '').trim();
    const performOrgName = String(item.performOrgName ?? '').trim();
    const catalogBusNo = String(
      (item as { catalogBusNo?: string }).catalogBusNo ?? '',
    ).trim();
    lines.push({
      requestId,
      requestTable: 'wkf_service_request',
      serviceCategoryCode: APPLY_KIND_CATEGORY_CODE[printCategory],
      itemName,
      itemCode: catalogBusNo || undefined,
      quantity: item.quantityValue,
      unitCode: String(item.quantityUnit ?? '').trim() || undefined,
      unitName: String(item.quantityUnit ?? '').trim() || undefined,
      prescriptionNo,
      chargeStatusEnum: item.statusCode,
      displayStatusEnumText: item.statusText,
      performOrgId: performOrgId || undefined,
      performOrgName: performOrgName || undefined,
    });
  }
  return lines;
}

/** 导诊识别采血费：目录 bus_no 或名称含「采血费」 */
function isGuidanceBloodCollectionFeeItem(item: PendingChargeItemRowDto): boolean {
  const catalogBusNo = String(
    (item as { catalogBusNo?: string }).catalogBusNo ?? '',
  ).trim();
  if (isBloodCollectionFeePrintItem(catalogBusNo)) {
    return true;
  }
  return String(item.itemName ?? '').trim().includes('采血费');
}

/**
 * 未退费耗材收费行 → 检验申请单附属打印行（数量带单位；由 print 层并入执行科室单）。
 */
function chargeItemsToDeviceCompanionPrintLines(
  items: PendingChargeItemRowDto[],
): NurseStationTreatmentLineDto[] {
  const lines: NurseStationTreatmentLineDto[] = [];
  for (const item of items) {
    const mapped = resolveChargeItemCategory(item);
    if (mapped.category !== 'device') {
      continue;
    }
    if (isRefundedChargeItem(item)) {
      continue;
    }
    const requestId =
      String(item.serviceId ?? '').trim() || String(item.chargeItemId ?? '').trim();
    if (!requestId) {
      continue;
    }
    const unit = String(item.quantityUnit ?? '').trim();
    lines.push({
      requestId,
      requestTable: 'wkf_device_request',
      itemName: String(item.itemName ?? '').trim(),
      quantity: item.quantityValue,
      unitCode: unit || undefined,
      unitName: unit || undefined,
      chargeStatusEnum: item.statusCode,
      displayStatusEnumText: item.statusText,
    });
  }
  return lines;
}

function formatChargeQuantity(item: PendingChargeItemRowDto): string {
  const display = String(item.quantityDisplay ?? '').trim();
  if (display) {
    return display;
  }
  const qty = item.quantityValue;
  if (qty === null || qty === undefined || String(qty).trim() === '') {
    return '—';
  }
  const unit = String(item.quantityUnit ?? '').trim();
  return unit ? `${qty}${unit}` : String(qty);
}

function mapChargeItemToOrderRow(item: PendingChargeItemRowDto): GuidanceOrderRow {
  const category = resolveChargeItemCategory(item);
  const statusText = String(item.statusText ?? '').trim() || '—';
  const feeSource =
    item.discountAmount !== null &&
    item.discountAmount !== undefined &&
    String(item.discountAmount).trim() !== ''
      ? item.discountAmount
      : item.totalPrice;
  // 与 chargeItemsToPrintLines / 附属耗材行同一套 requestId，供勾选过滤打印
  const printRequestId =
    String(item.serviceId ?? '').trim() || String(item.chargeItemId ?? '').trim();
  return {
    rowKey: String(item.chargeItemId ?? item.busNo ?? item.itemName ?? ''),
    printRequestId,
    category: category.category,
    categoryLabel: category.categoryLabel,
    itemName: String(item.itemName ?? '').trim() || '未命名项目',
    detailText: '',
    quantityText: formatChargeQuantity(item),
    usageText: String(item.performOrgName ?? '').trim(),
    feeText: formatFee(feeSource),
    statusText,
    statusClass: resolveStatusClass(statusText),
  };
}

function resolvePrintHospitalName(): string {
  const userInfo = userStore.userInfo as null | Record<string, unknown> | undefined;
  if (!userInfo) return '';
  const candidates = [userInfo.hospitalName, userInfo.tenantName, userInfo.orgName];
  for (const item of candidates) {
    const text = String(item ?? '').trim();
    if (text) return text;
  }
  return '';
}

function buildPrintPatient() {
  const row = currentQueueRow.value;
  return {
    patientName: row?.patientName ?? '',
    genderText: genderText.value === '—' ? '' : genderText.value,
    ageText: row?.ageText ?? '',
    encounterNo: row?.encounterBusNo ?? '',
  };
}

async function loadChargeQueue() {
  queueLoading.value = true;
  try {
    const body = {
      endDate: undefined as string | undefined,
      keyword: keyword.value.trim() || undefined,
      pageNo: queuePager.pageNo,
      pageSize: queuePager.pageSize,
      queueTabCode: queueTabCode.value,
      startDate: undefined as string | undefined,
    };
    const range = dateRange.value;
    if (range?.[0] && range[1]) {
      body.startDate = getLocalDayRangeDateTimeStrings(range[0]).startDate;
      body.endDate = getLocalDayRangeDateTimeStrings(range[1]).endDate;
    }
    const res = await httpPageOutpatientChargeQueue(body);
    const { content, totalCount } = parsePagedRowsFromApiData<ChargeQueueRowDto>(res);
    queueRecords.value = content;
    queueTotal.value = totalCount;
    if (
      selectedEncounterId.value &&
      !content.some((row) => row.encounterId === selectedEncounterId.value)
    ) {
      selectedEncounterId.value = '';
    }
  } finally {
    queueLoading.value = false;
  }
}

async function loadSelectedPatientOrders() {
  const encounterId = resolveEncounterIdForApi(selectedEncounterId.value);
  if (!encounterId) {
    chargeItems.value = [];
    clearOrderRowSelection();
    return;
  }
  sheetLoading.value = true;
  const paymentId = String(currentQueueRow.value?.paymentId ?? '').trim() || undefined;
  try {
    const chargeResult = await httpLoadPendingChargeItems({
      encounterId,
      includePriceExtension: true,
      paymentId,
    });
    chargeItems.value = chargeResult.items ?? [];
    // 明细刷新后旧勾选可能已失效，统一清空
    clearOrderRowSelection();
  } catch {
    chargeItems.value = [];
    clearOrderRowSelection();
  } finally {
    sheetLoading.value = false;
  }
}

const resetQueuePageAndLoad = () => {
  queuePager.pageNo = 1;
  void loadChargeQueue();
};

const debouncedQueueReload = useDebounceFn(resetQueuePageAndLoad, 400);

watch(keyword, () => {
  debouncedQueueReload();
});

watch(dateRange, () => {
  debouncedQueueReload();
});

watch(queueTabCode, () => {
  resetQueuePageAndLoad();
});

watch(selectedEncounterId, () => {
  activeOrderTab.value = 'all';
  clearOrderRowSelection();
  void loadSelectedPatientOrders();
});

function handleChoosePatient(row: ChargeQueueRowDto) {
  const id = String(row.encounterId ?? '');
  if (!id) return;
  if (selectedEncounterId.value === id) {
    void loadSelectedPatientOrders();
    return;
  }
  selectedEncounterId.value = id;
}

async function printApplyKind(applyKind: ServiceApplyKind) {
  if (!OUTPATIENT_NURSE_SERVICE_APPLY_PRINT_ENABLED) {
    ElMessage.warning('当前院点不支持打印检查/检验/治疗申请单');
    return;
  }
  const encounterId = resolveEncounterIdForApi(selectedEncounterId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  // 原有按钮始终打该类目默认全量，不受勾选影响
  const kindLines = printLinesOfKind(printLines.value, applyKind);
  if (kindLines.length === 0) {
    ElMessage.warning(`没有可打印的${SERVICE_APPLY_KIND_LABEL[applyKind]}申请单`);
    return;
  }
  printSubmitting.value = true;
  printingKind.value = applyKind;
  try {
    const row = currentQueueRow.value;
    const results = await printServiceApplyFromNurseTreatmentLines({
      applyKind,
      encounterId,
      patientId: preserveApiIdForRequest(row?.patientId) ?? undefined,
      patient: buildPrintPatient(),
      serviceLines: kindLines,
      // 检验单带出绑定耗材；检查/治疗暂不挂（无 basedOn 时避免误挂到检查单）
      companionLines: applyKind === 'lab' ? printCompanionDeviceLines.value : [],
      mergeByApplyKind: true,
      printMeta: {
        hospitalName: resolvePrintHospitalName(),
        departmentName: row?.organizationName ?? '',
        orderingPractitionerName: row?.doctorName ?? '',
      },
      orderDateText: row?.startTime ?? '',
    });
    const successCount = results.filter((item) => item.ok).length;
    if (successCount <= 0) {
      ElMessage.warning(`没有可打印的${SERVICE_APPLY_KIND_LABEL[applyKind]}申请单`);
      return;
    }
    ElMessage.success(`已提交 ${successCount} 张${SERVICE_APPLY_KIND_LABEL[applyKind]}申请单打印`);
  } finally {
    printSubmitting.value = false;
    printingKind.value = null;
  }
}

async function printAllApplyKinds() {
  if (!OUTPATIENT_NURSE_SERVICE_APPLY_PRINT_ENABLED) {
    ElMessage.warning('当前院点不支持打印检查/检验/治疗申请单');
    return;
  }
  const encounterId = resolveEncounterIdForApi(selectedEncounterId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const kinds = APPLY_KIND_ORDER.filter(
    (kind) => printLinesOfKind(printLines.value, kind).length > 0,
  );
  if (kinds.length === 0) {
    ElMessage.warning('当前患者没有可打印的申请单');
    return;
  }
  printSubmitting.value = true;
  printingKind.value = 'all';
  try {
    const row = currentQueueRow.value;
    let totalSuccess = 0;
    let userCancelled = false;
    for (const applyKind of kinds) {
      const results = await printServiceApplyFromNurseTreatmentLines({
        applyKind,
        encounterId,
        patientId: preserveApiIdForRequest(row?.patientId) ?? undefined,
        patient: buildPrintPatient(),
        serviceLines: printLinesOfKind(printLines.value, applyKind),
        companionLines: applyKind === 'lab' ? printCompanionDeviceLines.value : [],
        mergeByApplyKind: true,
        printMeta: {
          hospitalName: resolvePrintHospitalName(),
          departmentName: row?.organizationName ?? '',
          orderingPractitionerName: row?.doctorName ?? '',
        },
        orderDateText: row?.startTime ?? '',
      });
      totalSuccess += results.filter((item) => item.ok).length;
      if (results.some((item) => !item.ok && item.errorCode === 'USER_CANCELLED')) {
        userCancelled = true;
        break;
      }
    }
    if (userCancelled) {
      return;
    }
    if (totalSuccess <= 0) {
      ElMessage.warning('没有可打印的申请单');
      return;
    }
    ElMessage.success(`已提交 ${totalSuccess} 张申请单打印`);
  } finally {
    printSubmitting.value = false;
    printingKind.value = null;
  }
}

/** 只打印开立表已勾选的检查/检验/治疗申请单 */
async function printSelectedApplyKinds() {
  if (!OUTPATIENT_NURSE_SERVICE_APPLY_PRINT_ENABLED) {
    ElMessage.warning('当前院点不支持打印检查/检验/治疗申请单');
    return;
  }
  if (!showOrderRowSelect.value) {
    return;
  }
  const encounterId = resolveEncounterIdForApi(selectedEncounterId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  if (selectedOrderRowKeys.value.length === 0) {
    ElMessage.warning('请先勾选要打印的项目');
    return;
  }
  const kinds = APPLY_KIND_ORDER.filter(
    (kind) => resolveSelectedPrintServiceLinesForKind(kind).length > 0,
  );
  if (kinds.length === 0) {
    ElMessage.warning('勾选内容中没有可打印的申请单');
    return;
  }
  printSubmitting.value = true;
  printingKind.value = 'selected';
  try {
    const row = currentQueueRow.value;
    let totalSuccess = 0;
    let userCancelled = false;
    for (const applyKind of kinds) {
      const kindLines = resolveSelectedPrintServiceLinesForKind(applyKind);
      const results = await printServiceApplyFromNurseTreatmentLines({
        applyKind,
        encounterId,
        patientId: preserveApiIdForRequest(row?.patientId) ?? undefined,
        patient: buildPrintPatient(),
        serviceLines: kindLines,
        companionLines:
          applyKind === 'lab'
            ? resolveSelectedPrintCompanionDeviceLines(kindLines.length > 0)
            : [],
        mergeByApplyKind: true,
        printMeta: {
          hospitalName: resolvePrintHospitalName(),
          departmentName: row?.organizationName ?? '',
          orderingPractitionerName: row?.doctorName ?? '',
        },
        orderDateText: row?.startTime ?? '',
      });
      totalSuccess += results.filter((item) => item.ok).length;
      if (results.some((item) => !item.ok && item.errorCode === 'USER_CANCELLED')) {
        userCancelled = true;
        break;
      }
    }
    if (userCancelled) {
      return;
    }
    if (totalSuccess <= 0) {
      ElMessage.warning('勾选内容中没有可打印的申请单');
      return;
    }
    ElMessage.success(`已提交 ${totalSuccess} 张勾选申请单打印`);
  } finally {
    printSubmitting.value = false;
    printingKind.value = null;
  }
}

onMounted(() => {
  void loadChargeQueue();
});
</script>

<template>
  <div class="guidance-app">
    <header class="guidance-topbar">
      <div class="guidance-brand">
        <div class="guidance-brand-logo">十</div>
        <div>
          <div class="guidance-brand-title">门诊导诊工作台</div>
          <div class="guidance-brand-sub">{{ hospitalName }}</div>
        </div>
      </div>
    </header>

    <div class="guidance-main">
      <aside class="guidance-queue-panel">
        <div class="guidance-queue-head">
          <div class="guidance-queue-title">
            患者队列
            <span class="guidance-count">{{ queueTotal }}</span>
          </div>
          <button
            type="button"
            class="guidance-icon-btn"
            title="刷新队列"
            :disabled="queueLoading"
            @click="loadChargeQueue"
          >
            ↻
          </button>
        </div>

        <div class="guidance-search-box">
          <span class="guidance-search-icon">🔍</span>
          <input v-model="keyword" placeholder="搜索姓名 / 业务号" autocomplete="off" />
        </div>

        <div class="guidance-filter-tabs">
          <button
            v-for="opt in QUEUE_TAB_OPTIONS"
            :key="opt.value"
            type="button"
            class="guidance-ftab"
            :class="{ active: queueTabCode === opt.value }"
            @click="queueTabCode = opt.value"
          >
            {{ opt.label }}
          </button>
        </div>

        <div class="guidance-date-row">
          <ElDatePicker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始"
            end-placeholder="结束"
            unlink-panels
            clearable
            :shortcuts="dateRangeShortcuts"
          />
        </div>

        <div class="guidance-queue-list">
          <div v-if="queueRecords.length === 0" class="guidance-empty-small">
            {{ queueLoading ? '正在载入就诊…' : '暂无符合条件的患者' }}
          </div>
          <button
            v-for="row in queueRecords"
            :key="row.encounterId"
            type="button"
            class="guidance-q-item"
            :class="{ active: row.encounterId === selectedEncounterId }"
            @click="handleChoosePatient(row)"
          >
            <div class="guidance-q-main">
              <div class="guidance-q-row1">
                <span class="guidance-q-name">{{ row.patientName || '—' }}</span>
                <span class="guidance-q-meta">
                  {{ chargeQueueGenderDisplay(row) }} · {{ row.ageText || '—' }}
                </span>
                <span
                  class="guidance-badge"
                  :class="row.queueLabelCode === QUEUE_TAB.SETTLED ? 'settled' : 'pending'"
                >
                  {{ row.queueLabelCode === QUEUE_TAB.SETTLED ? '已结算' : '待收费' }}
                </span>
              </div>
              <div class="guidance-q-row2">{{ row.organizationName || '—' }}</div>
              <div class="guidance-q-row3">
                <span class="guidance-q-wait">{{ row.startTime || '—' }}</span>
                <span>{{ row.encounterBusNo || '' }}</span>
              </div>
            </div>
          </button>
        </div>

        <div class="guidance-queue-pager">
          <ElPagination
            v-model:current-page="queuePager.pageNo"
            v-model:page-size="queuePager.pageSize"
            :disabled="queueLoading"
            :page-sizes="[10, 20, 50]"
            :total="queueTotal"
            background
            layout="total, prev, pager, next"
            small
            @current-change="loadChargeQueue"
            @size-change="
              () => {
                queuePager.pageNo = 1;
                loadChargeQueue();
              }
            "
          />
        </div>
      </aside>

      <section class="guidance-detail-panel">
        <div v-if="!selectedEncounterId" class="guidance-empty">请从左侧队列中选择一位患者</div>

        <template v-else>
          <div class="guidance-patient-card">
            <div class="guidance-pc-head">
              <div class="guidance-pc-avatar">{{ patientInitial }}</div>
              <div class="guidance-pc-id">
                <div class="guidance-pc-name">
                  {{ currentQueueRow?.patientName || '—' }}
                  <span class="guidance-badge" :class="isSettledSelected ? 'settled' : 'pending'">
                    {{ statusLabel }}
                  </span>
                </div>
                <div class="guidance-pc-sub">
                  {{ genderText }} · {{ currentQueueRow?.ageText || '—' }} ·
                  {{ currentQueueRow?.organizationName || '—' }} ·
                  {{ currentQueueRow?.doctorName || '—' }}
                </div>
              </div>
              <div v-if="OUTPATIENT_NURSE_SERVICE_APPLY_PRINT_ENABLED" class="guidance-pc-actions">
                <span class="guidance-btn-wrap">
                  <button
                    type="button"
                    class="guidance-btn guidance-btn-ghost"
                    :disabled="!canPrintExam"
                    @click="printApplyKind('exam')"
                  >
                    {{ printingKind === 'exam' ? '打印中…' : '打印检查单' }}
                  </button>
                  <i v-if="printableExamCount > 0" class="guidance-btn-dot" aria-hidden="true"></i>
                </span>
                <span class="guidance-btn-wrap">
                  <button
                    type="button"
                    class="guidance-btn guidance-btn-ghost"
                    :disabled="!canPrintLab"
                    @click="printApplyKind('lab')"
                  >
                    {{ printingKind === 'lab' ? '打印中…' : '打印检验单' }}
                  </button>
                  <i v-if="printableLabCount > 0" class="guidance-btn-dot" aria-hidden="true"></i>
                </span>
                <span class="guidance-btn-wrap">
                  <button
                    type="button"
                    class="guidance-btn guidance-btn-soft"
                    :disabled="!canPrintTreatment"
                    @click="printApplyKind('treatment')"
                  >
                    {{ printingKind === 'treatment' ? '打印中…' : '打印治疗单' }}
                  </button>
                  <i
                    v-if="printableTreatmentCount > 0"
                    class="guidance-btn-dot"
                    aria-hidden="true"
                  ></i>
                </span>
                <button
                  type="button"
                  class="guidance-btn guidance-btn-primary"
                  :disabled="!canPrintAny"
                  @click="printAllApplyKinds"
                >
                  {{ printingKind === 'all' ? '打印中…' : '一键打印申请单' }}
                </button>
                <button
                  v-if="showOrderRowSelect"
                  type="button"
                  class="guidance-btn guidance-btn-soft"
                  :disabled="!canPrintSelected"
                  @click="printSelectedApplyKinds"
                >
                  {{ printingKind === 'selected' ? '打印中…' : '只打印已勾选' }}
                </button>
              </div>
            </div>

            <div class="guidance-pc-info">
              <div class="guidance-info-item">
                <span class="k">就诊业务号</span>
                <span class="v">{{ currentQueueRow?.encounterBusNo || '—' }}</span>
              </div>
              <div class="guidance-info-item">
                <span class="k">接诊医生</span>
                <span class="v">{{ currentQueueRow?.doctorName || '—' }}</span>
              </div>
              <div class="guidance-info-item">
                <span class="k">挂号时间</span>
                <span class="v">{{ currentQueueRow?.startTime || '—' }}</span>
              </div>
              <div class="guidance-info-item">
                <span class="k">挂号科室</span>
                <span class="v">{{ currentQueueRow?.organizationName || '—' }}</span>
              </div>
              <div class="guidance-info-item">
                <span class="k">收费状态</span>
                <span class="v">{{ statusLabel }}</span>
              </div>
              <div class="guidance-info-item">
                <span class="k">开立项目</span>
                <span class="v money">
                  <template v-if="sheetLoading">加载中…</template>
                  <template v-else>{{ orderTabCounts.all }} 项</template>
                </span>
              </div>
            </div>
          </div>

          <div v-loading="sheetLoading" class="guidance-card">
            <div class="guidance-card-head">
              <span class="guidance-card-title">开立内容</span>
              <div class="guidance-tabs">
                <button
                  v-for="tab in ORDER_TAB_OPTIONS"
                  :key="tab.code"
                  type="button"
                  class="guidance-tab"
                  :class="{ active: activeOrderTab === tab.code }"
                  @click="activeOrderTab = tab.code"
                >
                  {{ tab.label }}
                  <span class="num">{{ orderTabCounts[tab.code] }}</span>
                </button>
              </div>
            </div>

            <div class="guidance-orders-body">
              <div v-if="displayedOrderRows.length === 0" class="guidance-empty-block">
                {{ sheetLoading ? '正在加载开立内容…' : '暂无符合条件的开立记录' }}
              </div>
              <table v-else>
                <thead>
                  <tr>
                    <th v-if="showOrderRowSelect" class="guidance-th-check">
                      <input
                        type="checkbox"
                        class="guidance-row-check"
                        :checked="allDisplayedOrderRowsSelected"
                        :indeterminate.prop="someDisplayedOrderRowsSelected"
                        title="全选当前列表"
                        @change="toggleSelectAllDisplayedOrderRows"
                      />
                    </th>
                    <th class="guidance-th-type">类型</th>
                    <th>项目内容</th>
                    <th style="width: 90px">数量</th>
                    <th>执行科室</th>
                    <th style="width: 100px">状态</th>
                    <th style="width: 100px">费用</th>
                  </tr>
                </thead>
                <tbody>
                  <tr
                    v-for="row in displayedOrderRows"
                    :key="row.rowKey"
                    :class="{
                      'is-row-selected': showOrderRowSelect && isOrderRowSelected(row.rowKey),
                      'is-row-selectable': showOrderRowSelect,
                    }"
                    @click="handleOrderRowClick(row, $event)"
                  >
                    <td v-if="showOrderRowSelect" class="guidance-td-check">
                      <input
                        type="checkbox"
                        class="guidance-row-check"
                        :checked="isOrderRowSelected(row.rowKey)"
                        :aria-label="`选择 ${row.itemName}`"
                        @change="toggleOrderRowSelect(row.rowKey)"
                      />
                    </td>
                    <td class="guidance-td-type">
                      <span
                        class="guidance-type-tag"
                        :class="{
                          'is-lab': row.category === 'lab',
                          'is-treatment': row.category === 'treatment',
                          'is-western': row.category === 'western',
                          'is-device': row.category === 'device',
                        }"
                      >
                        {{ row.categoryLabel }}
                      </span>
                    </td>
                    <td>
                      <div class="guidance-td-name">{{ row.itemName }}</div>
                      <div v-if="row.detailText" class="guidance-td-sub">{{ row.detailText }}</div>
                    </td>
                    <td>{{ row.quantityText }}</td>
                    <td>
                      <span v-if="row.usageText">{{ row.usageText }}</span>
                      <span v-else style="color: #93a1b0">—</span>
                    </td>
                    <td>
                      <span class="guidance-pill" :class="row.statusClass">{{
                        row.statusText
                      }}</span>
                    </td>
                    <td class="guidance-td-fee">{{ row.feeText }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </template>
      </section>
    </div>
  </div>
</template>
