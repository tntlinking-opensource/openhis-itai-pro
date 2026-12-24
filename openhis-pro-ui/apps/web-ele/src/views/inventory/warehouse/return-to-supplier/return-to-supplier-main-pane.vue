<!--
  药库退货单右侧主区：InvMainShell + InvDocActions + 单头 + 明细表格。
-->
<script setup lang="ts">
import type { FormItemConfig, TableColumn } from '@zxplat-core/table-layout-ui';

import type { VxeGridProps, VxeGridPropTypes } from '#/adapter/vxe-table';
import type {
  LinkableGoodsReceiptListRowDto,
  ReturnableInboundLineDto,
  ReturnToSupplierDetailLineDto,
  ReturnToSupplierLineDto,
  WarehouseOptionDto,
} from '#/api/inventory/warehouse/return-to-supplier';
import type { ApiOptionItem } from '#/types/api-response';
import type { InboundProductUnitBand } from '#/utils/inventory/inbound-product-unit-bands';

import type { FormInstance } from 'element-plus';

import {
  computed,
  nextTick,
  reactive,
  ref,
  toRef,
  watch,
  onBeforeUnmount,
  onDeactivated,
} from 'vue';

import { Trash2 } from '@zxplat/icons';
import { useUserStore } from '@zxplat/stores';
import { formatDateTime } from '@zxplat/utils';

import InvDocActions from '@inventory/components/inv-doc-actions.vue';
import InvDocAmountSummaryBar from '@inventory/components/inv-doc-amount-summary-bar.vue';
import InvDocGridToolbar from '@inventory/components/inv-doc-grid-toolbar.vue';
import InvDocTraceScanBridge from '@inventory/components/inv-doc-trace-scan-bridge.vue';
import InvDocLinkPickerDialog from '@inventory/components/inv-doc-link-picker-dialog.vue';
import InvMainShell from '@inventory/components/inv-main-shell.vue';
import InvPrimaryBtn from '@inventory/components/inv-primary-btn.vue';
import { useFinanceApprovalViewSummary } from '#/composables/use-finance-approval-view-summary';
import { bindInvDocCompactColumns } from '#/composables/use-inv-doc-compact-columns';
import { useSelectOptionKeywordFilter } from '#/composables/use-select-option-keyword-filter';
import {
  ElAlert,
  ElButton,
  ElDatePicker,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
} from 'element-plus';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { useInventoryDocGridEdit } from '#/composables/use-inventory-doc-grid-edit';
import { useInvDocParentSyncSession } from '#/composables/use-inv-doc-parent-sync-session';
import {
  clearInvDocDraftCacheAfterSave,
  INV_DOC_DRAFT_SCENE,
} from '#/utils/inventory/inv-doc-draft-cache';
import {
  agreeReturnToSupplierApi,
  createReturnToSupplierApi,
  getLinkableGoodsReceiptDetailApi,
  getReturnToSupplierDetailApi,
  pageLinkableGoodsReceiptsApi,
  rejectReturnToSupplierApi,
  removeReturnToSupplierApi,
  submitReturnToSupplierApprovalApi,
  updateReturnToSupplierApi,
  withdrawReturnToSupplierApprovalApi,
  WHS_RT_CATEGORY_STOCK,
  WHS_RT_LOCATION_TYPE_CABINET,
} from '#/api/inventory/warehouse/return-to-supplier';
import SectionTitle from '#/components/layouts/section-title.vue';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  applyProductPickToInvDocLineLocationStores,
  buildInvDocLineLocationStoreColumns,
  mapDetailLineLocationStoresToRow,
  normalizeInvDocLineStoreId,
  packInvDocLineLocationStoresForApi,
  useInvDocLineWarehouseStoreOptions,
  reloadInvDocGridColumns,
} from '#/utils/inventory/inv-doc-line-location-store';
import { MSFX_HIS_SCENE } from '#/msfx/constants';
import MsfxUploadStatusBar from '#/msfx/components/msfx-upload-status-bar.vue';
import { getMsfxSupplierMapBySupplierIdApi } from '#/api/msfx/supplier-map';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import {
  INV_ALL_LOCATIONS_FILTER_ID,
  INV_ALL_WAREHOUSES_LABEL,
  isSpecificInventoryLocationId,
  resolveInvDocApprovedByName,
  resolveInvDocPreparedByName,
  resolveInvDocPrintApplyTimeText,
  resolveSpecificInventoryLocationId,
  warnInventoryLocationRequired,
} from '#/utils/inventory/inventory-workbench-list';
import {
  buildInventoryLocationHeadFormRules,
  clearInventoryHeadFormValidation,
  validateInventoryHeadFormFields,
} from '#/utils/inventory/inventory-doc-head-form-validation';
import { withInvDocLinkPickerEnrichedColumns } from '#/utils/inventory/inv-doc-link-picker-display';
import {
  buildInvDocumentTitle,
  printInvDocument,
  resolveInvPrintProductBusNo,
} from '#/utils/print/print-inv-document';
import { resolvePrintHospitalName } from '#/utils/print/resolve-print-hospital-name';
import {
  canConvertDisplayQtyToSplitForBands,
  convertInboundUnitPriceBetweenBandKinds,
  findInboundUnitBandByKind,
  persistDisplayQtyAsSplitForBands,
  resolveInboundLinePersistUnitCodeForBands,
} from '#/utils/inventory/inbound-product-unit-bands';
import {
  applyHydratedInventoryDetailQtyToRow,
  applyInventoryRowQtyUnitList,
  handleWarehouseNonInboundUnitBandChanged,
  hydrateInventoryDetailLineQtyForGrid,
} from '#/utils/inventory/inventory-doc-grid-common';
import {
  INV_DOC_UPSTREAM_HINT,
  INV_DOC_UPSTREAM_WELCOME,
  hasNonEmptyBusNo,
  mapReturnableLinkLineToGridRow,
  warnInventoryDocRestriction,
} from '#/utils/inventory/inventory-doc-restrictions';
import {
  isStockOutDocumentEditableStatus,
  isStockOutDocumentRemovableStatus,
  buildStockOutDocActionFlags,
  stockOutStatusLabel,
  normalizeStockOutStatusSort,
} from '#/utils/inventory/stock-out-doc-actions';
import {
  formatInventoryLineTotal,
  formatPurchaseMoneyDisplay,
  sumMoneyThenSettle,
} from '#/utils/format/money-scale';
import { resolveLoginPractitionerIdForRequest } from '#/utils/format/preserve-api-id';

defineOptions({ name: 'InventoryWarehouseReturnToSupplierMainPane' });

interface MedicinePickCell {
  id?: number | string;
  name?: string;
}

interface ReturnPreviewRow {
  id: string;
  medicinePick?: MedicinePickCell | Record<string, unknown>;
  itemTable?: string;
  itemId?: number | string;
  productName: string;
  itemQuantity?: number;
  unitCode: string;
  unitCodeDictText?: string;
  unitBands?: InboundProductUnitBand[];
  selectedBandKind?: string;
  unitList?: Array<{ label: string; value: string }>;
  __prevBandKind?: string;
  /** 关联进货行落库时的 unitCode，保存须与进货行一致 */
  inboundPersistedUnitCode?: string;
  /** 行单价（与进货/退货落库价同口径，按当前展示带显示；切带时跨带线性换算） */
  price?: number;
  /** 行合计金额展示（进价侧可至三位；详情回显后端，编辑态本地重算） */
  totalPrice?: string;
  lotNumber: string;
  traceNo: string;
  reason: string;
  remake: string;
  sourceLocationStoreId?: number | string;
  sourceLocationStoreName?: string;
}

interface Props {
  /** 侧栏当前单据行（制单人/审批人与队列卡片同口径） */
  queueCardRow?: null | Record<string, unknown>;
  busNo?: string;
  isDraftOrder?: boolean;
  /** 侧栏草稿稳定 id（_clientDraftId），用于 session 缓存隔离 */
  clientDraftId?: string;
  resetKey?: number;
  warehouseOptions: WarehouseOptionDto[];
  supplierOptions?: ApiOptionItem[];
  applyTime?: string;
  /** 未选中任何单据时展示欢迎空态（引导从进货单新建） */
  showWelcomeEmpty?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  queueCardRow: null,
  busNo: '',
  isDraftOrder: false,
  clientDraftId: '',
  resetKey: 0,
  warehouseOptions: () => [],
  supplierOptions: () => [],
  applyTime: undefined,
  showWelcomeEmpty: false,
});

const emit = defineEmits<{
  createFromUpstream: [row: LinkableGoodsReceiptListRowDto];
  documentRemoved: [];
  documentSaved: [{ busNo?: string }];
}>();

/** 供应商下拉：名称 / 拼音 / 五笔过滤 */
const {
  displayedOptions: displayedSupplierOptions,
  filterMethod: filterSupplierOptions,
  onVisibleChange: onSupplierSelectVisibleChange,
} = useSelectOptionKeywordFilter(toRef(props, 'supplierOptions'));

const userStore = useUserStore();

function nowIsoLocal(): string {
  const d = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

function normalizeLocationId(v?: number | string | null): number | string | undefined {
  if (v === undefined || v === null || v === '') return undefined;
  if (typeof v === 'number') return Number.isFinite(v) ? v : undefined;
  const s = String(v).trim();
  if (s === '') return undefined;
  if (!/^\d+$/.test(s)) return s;
  const n = Number(s);
  return Number.isSafeInteger(n) ? n : s;
}

function isPresentItemId(v: unknown): boolean {
  if (v === undefined || v === null) return false;
  return String(v).trim() !== '';
}

const headerBusNo = ref<string | undefined>(undefined);
const originalBusNo = ref<string | undefined>(undefined);
const sourceLocationId = ref<number | string | undefined>(undefined);
const purposeLocationId = ref<number | string | undefined>(undefined);
const purposeWarehouseIdUnused = ref<number | string | undefined>(undefined);
const {
  sourceStoreOptions,
  sourceStoreColumnVisible,
  storeColumnsLayoutRevision,
  purposeStoreOptions,
  noteDetailLinesHaveStores,
  reloadStoreOptionsForWarehouse,
} = useInvDocLineWarehouseStoreOptions({
  sourceWarehouseId: sourceLocationId,
  purposeWarehouseId: purposeWarehouseIdUnused,
});

const headFormRef = ref<FormInstance>();

const headFormModel = computed(() => ({
  sourceLocationId: sourceLocationId.value ?? '',
}));

const headFormRules = computed(() => {
  const rules = {
    ...buildInventoryLocationHeadFormRules({
      sourceLocationId: '药库',
    }),
  } as Record<string, unknown>;
  return rules;
});

const supplierId = ref<number | string | undefined>(undefined);
/** 码上放心供应商 ent_id（202 上传必填） */
const msfxSupplierEntId = ref('');
const msfxSupplierEntName = ref('');
const detailStatusEnum = ref<number | undefined>(undefined);
const headApplyTime = ref(formatDateTime(new Date()));
const saving = ref(false);

/** 明细金额变更计数：驱动页脚合计重算（网格 data 非响应式） */
const linesAmountRevision = ref(0);

/** 标记明细金额已变，触发页脚合计刷新 */
function bumpLinesAmountRevision() {
  linesAmountRevision.value += 1;
}

const linkInboundVisible = ref(false);
const linkInboundLoading = ref(false);
const linkInboundQueryParams = ref<{
  keyword: string;
  pageNo: number;
  pageSize: number;
  warehouseId: number | string;
}>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  warehouseId: INV_ALL_LOCATIONS_FILTER_ID,
});
const linkInboundTotal = ref(0);
const linkInboundRecords = ref<LinkableGoodsReceiptListRowDto[]>([]);

/** 关联进货单弹窗：药库下拉（含「全部库房」） */
const linkInboundWarehouseOptions = computed(() => {
  const rows = (props.warehouseOptions ?? [])
    .filter((row) => isSpecificInventoryLocationId(row.locationId))
    .map((row) => ({
      label: String(row.displayName ?? row.locationId ?? ''),
      value: row.locationId as number | string,
    }));
  return [{ label: INV_ALL_WAREHOUSES_LABEL, value: INV_ALL_LOCATIONS_FILTER_ID }, ...rows];
});

/** 弹窗查询：取具体药库，否则「全部库房」= '0' */
function resolveLinkInboundSourceLocationId(): number | string {
  const wh = resolveSpecificInventoryLocationId(linkInboundQueryParams.value.warehouseId);
  if (wh) return wh;
  return INV_ALL_LOCATIONS_FILTER_ID;
}

/** 归一弹窗库房筛选（兼容 select 多选数组回传） */
function normalizeLinkInboundWarehouseId(raw: unknown): number | string {
  if (Array.isArray(raw)) {
    const first = raw[0];
    if (first === undefined || first === null) return INV_ALL_LOCATIONS_FILTER_ID;
    return first as number | string;
  }
  if (raw === undefined || raw === null || raw === '') return INV_ALL_LOCATIONS_FILTER_ID;
  return raw as number | string;
}

/** 弹窗内切换药库后立即重查 */
function handleLinkInboundWarehouseChange(value: unknown) {
  linkInboundQueryParams.value.warehouseId = normalizeLinkInboundWarehouseId(value);
  linkInboundQueryParams.value.pageNo = 1;
  void fetchLinkableGoodsReceipts();
}

const linkInboundFormItems = computed<FormItemConfig[]>(() => [
  {
    label: '药库',
    prop: 'warehouseId',
    type: 'select',
    placeholder: '全部库房',
    filterable: true,
    clearable: false,
    multiple: false,
    options: linkInboundWarehouseOptions.value,
    onChange: handleLinkInboundWarehouseChange,
  },
  {
    label: '关键字',
    prop: 'keyword',
    type: 'input',
    placeholder: '进货单号/关键字',
  },
]);

const linkInboundTableColumns = computed<TableColumn[]>(() =>
  withInvDocLinkPickerEnrichedColumns([
    { type: 'index', label: '序号', width: 58, align: 'center' },
    { prop: 'busNo', label: '进货单号', minWidth: 160, showOverflowTooltip: true },
    { prop: 'supplierName', label: '供应商', minWidth: 160, showOverflowTooltip: true },
    { prop: 'applyTime', label: '制单时间', minWidth: 160, slot: 'applyTime' },
    { label: '操作', width: 88, align: 'center', fixed: 'right', slot: 'rowActions' },
  ]),
);

const isNewDraft = computed(() => !headerBusNo.value);
const { fromFinanceApproval, showFinanceApprovalSummary, financeApprovalSummaryItems } =
  useFinanceApprovalViewSummary();
const documentEditable = computed(
  () =>
    !fromFinanceApproval.value &&
    (isNewDraft.value || isStockOutDocumentEditableStatus(detailStatusEnum.value)),
);
const hasLinkedUpstream = computed(() => hasNonEmptyBusNo(originalBusNo.value));
const linesGridEditable = computed(() => documentEditable.value && hasLinkedUpstream.value);

const headerStatusText = computed(() => {
  if (isNewDraft.value) return '编辑中';
  return stockOutStatusLabel(detailStatusEnum.value);
});

const docActionFlags = computed(() => {
  const hasPersistedBusNo = Boolean(headerBusNo.value);
  const base = buildStockOutDocActionFlags({
    hasPersistedBusNo,
    isDraft: isNewDraft.value,
    status: detailStatusEnum.value,
  });
  const busy = saving.value;
  const upstreamRequired = isNewDraft.value && !hasLinkedUpstream.value;
  return {
    ...base,
    saveDisabled: base.saveDisabled || busy || upstreamRequired,
    saveAndSubmitDisabled: base.saveAndSubmitDisabled || busy || upstreamRequired,
    // 已落库单据才可打印
    printDisabled: busy || !hasPersistedBusNo,
  };
});

/** 单头「从进货单选择」：非草稿可先选后建；草稿可编辑时可更换关联 */
const canEditOriginalBusNo = computed(() => !isNewDraft.value || documentEditable.value);

function initHeadApplyTimeFromContext() {
  const p = String(props.applyTime ?? '').trim();
  headApplyTime.value = p
    ? p.includes('T')
      ? p.replace('T', ' ')
      : p
    : formatDateTime(new Date());
}

function resolveOccurrenceTimeForApi(): string {
  const fromHead = String(headApplyTime.value ?? '').trim();
  const fromParent = String(props.applyTime ?? '').trim();
  const t = fromHead || fromParent;
  if (t === '') return formatDateTime(new Date());
  return t.includes('T') ? t.replace('T', ' ') : t;
}

function resolveApplyClockForSubmit(): string {
  const raw = resolveOccurrenceTimeForApi();
  return raw.includes('T') ? raw : raw.replace(' ', 'T');
}

function createEmptyRow(): ReturnPreviewRow {
  return {
    id: `new-${Date.now()}-${Math.random().toString(36).slice(2, 9)}`,
    medicinePick: undefined,
    itemTable: undefined,
    itemId: undefined,
    productName: '',
    itemQuantity: undefined,
    unitCode: '',
    price: undefined,
    totalPrice: '',
    lotNumber: '',
    traceNo: '',
    reason: '',
    remake: '',
  };
}

/** 详情/预填行金额展示：后端落库额 → 进价侧展示串（可至三位） */
function formatReturnDetailTotalAmount(total: unknown, categoryCode?: unknown): string {
  if (total === undefined || total === null || total === '') return '';
  const n = Number(total);
  if (!Number.isFinite(n)) return String(total).trim();
  return formatPurchaseMoneyDisplay(n, categoryCode);
}

/** 编辑态：同计量带数量 × 单价刷新行合计（详情回显不覆盖后端落库总额） */
function recalcReturnToSupplierLineTotal(row: ReturnPreviewRow) {
  const qty = Number(row.itemQuantity);
  const unit = Number(row.price);
  row.totalPrice =
    Number.isFinite(qty) && Number.isFinite(unit) ? formatInventoryLineTotal(qty, unit) : '';
  bumpLinesAmountRevision();
}

function applyReturnRowUnitList(row: ReturnPreviewRow): void {
  applyInventoryRowQtyUnitList(row);
}

/** 切换退货计量带：换算数量，并按当前协商进价跨带派生展示单价（禁止目录槽价覆盖） */
function handleReturnToSupplierUnitBandChanged(row: ReturnPreviewRow): void {
  const oldK = String(row.__prevBandKind ?? '')
    .trim()
    .toUpperCase();
  const prevPrice = Number(row.price);
  handleWarehouseNonInboundUnitBandChanged(row, {
    getQty: () => Number(row.itemQuantity ?? 0),
    setQty: (qty) => {
      row.itemQuantity = qty;
    },
    onAfterChanged: () => {
      const newK = String(row.selectedBandKind ?? '')
        .trim()
        .toUpperCase();
      const bands = row.unitBands ?? [];
      // 进货/退货落库价与行 unitCode 同口径，切带时从旧带线性换到新带，勿吃目录 PACKAGE 槽价
      if (
        oldK &&
        newK &&
        oldK !== newK &&
        oldK !== 'LEGACY' &&
        newK !== 'LEGACY' &&
        Number.isFinite(prevPrice) &&
        bands.length > 0
      ) {
        const converted = convertInboundUnitPriceBetweenBandKinds(prevPrice, oldK, newK, bands);
        if (converted !== undefined && Number.isFinite(converted)) {
          row.price = converted;
        }
      }
      const band = findInboundUnitBandByKind(bands, newK);
      const code = String(band?.unitCode ?? '').trim();
      if (code) {
        row.unitCode = code;
      }
      recalcReturnToSupplierLineTotal(row);
    },
  });
}

function mapReturnableInboundLineToGrid(
  ln: ReturnableInboundLineDto,
  rowIdx: number,
): ReturnPreviewRow {
  const base = mapReturnableLinkLineToGridRow<ReturnPreviewRow>(ln, rowIdx);
  base.inboundPersistedUnitCode = String(ln.unitCode ?? '').trim();
  // 进货落库价与进货 unitCode 同口径（桶/支等），禁止再当 PACKAGE 锚去除以包装比
  const linePrice = ln.price === undefined || ln.price === null ? undefined : Number(ln.price);
  base.price = Number.isFinite(linePrice as number) ? (linePrice as number) : undefined;
  if (ln.totalPrice !== undefined && ln.totalPrice !== null) {
    base.totalPrice = formatReturnDetailTotalAmount(
      ln.totalPrice,
      (ln as { productCatalog?: { categoryCode?: string }; categoryCode?: string }).productCatalog
        ?.categoryCode ?? (ln as { categoryCode?: string }).categoryCode,
    );
  } else {
    recalcReturnToSupplierLineTotal(base);
  }
  applyProductPickToInvDocLineLocationStores(ln as Record<string, unknown>, base, {
    defaultPurposeFromPick: false,
  });
  return base;
}

function mapDetailLineToGrid(ln: ReturnToSupplierDetailLineDto, rowIdx: number): ReturnPreviewRow {
  const itemIdRaw = ln.itemId;
  const idStr =
    ln.id !== undefined && ln.id !== null
      ? `ln-${String(ln.id)}`
      : itemIdRaw !== undefined && itemIdRaw !== null
        ? `ln-item-${String(itemIdRaw)}-${rowIdx}`
        : `ln-x-${rowIdx}`;
  const name = String(ln.productName ?? '').trim();
  // 退货落库价与行 unitCode 同口径；详情按落库价直显，禁止再当 PACKAGE 锚除比
  const linePrice = ln.price === undefined || ln.price === null ? undefined : Number(ln.price);
  const row: ReturnPreviewRow = {
    id: idStr,
    medicinePick: name
      ? {
          id: itemIdRaw as number | string | undefined,
          name,
          ...(String(
            (ln.productCatalog as { productBusNo?: string } | null | undefined)?.productBusNo ?? '',
          ).trim()
            ? {
                busNo: String(
                  (ln.productCatalog as { productBusNo?: string }).productBusNo ?? '',
                ).trim(),
              }
            : {}),
        }
      : undefined,
    itemTable: ln.itemTable,
    itemId: itemIdRaw,
    productName: name,
    itemQuantity: ln.itemQuantity === undefined ? undefined : Number(ln.itemQuantity),
    unitCode: String(ln.unitCode ?? ''),
    price: Number.isFinite(linePrice as number) ? (linePrice as number) : undefined,
    totalPrice: formatReturnDetailTotalAmount(
      ln.totalPrice,
      (ln.productCatalog as { categoryCode?: string } | null | undefined)?.categoryCode ??
        (ln as { categoryCode?: string }).categoryCode,
    ),
    lotNumber: String(ln.lotNumber ?? ''),
    traceNo: String(ln.traceNo ?? ''),
    reason: String(ln.reason ?? ''),
    remake: String(ln.remake ?? ''),
  };
  const hydrated = hydrateInventoryDetailLineQtyForGrid({
    itemQuantity: row.itemQuantity,
    unitCode: row.unitCode,
    // 仅回填真实字典文案；裸 unitCode 交给 hydrate/计量带解析
    unitCodeDictText: String(ln.unitCodeDictText ?? '').trim() || undefined,
    productCatalog: ln.productCatalog,
  });
  applyHydratedInventoryDetailQtyToRow(row, hydrated);
  applyReturnRowUnitList(row);
  mapDetailLineLocationStoresToRow(
    ln as Record<string, unknown>,
    row,
    purposeStoreOptions.value,
    sourceStoreOptions.value,
  );
  return row;
}

function isReturnToSupplierRowComplete(row: ReturnPreviewRow): boolean {
  if (!String(row.itemTable ?? '').trim() || !isPresentItemId(row.itemId)) return false;
  const qty = Number(row.itemQuantity);
  if (!Number.isFinite(qty) || qty <= 0) return false;
  return !!String(row.unitCode ?? '').trim();
}

let returnToSupplierGridEdit!: ReturnType<typeof useInventoryDocGridEdit<ReturnPreviewRow>>;

function buildReturnToSupplierColumns(): VxeGridPropTypes.Column[] {
  return [
  { type: 'checkbox', width: 48, fixed: 'left', align: 'center' },
  { type: 'seq', title: '序号', width: 52, fixed: 'left', align: 'center' },
  {
    field: 'productName',
    title: '项目名称',
    minWidth: 200,
    fixed: 'left',
    showOverflow: true,
  },
  {
    field: '_qtyUnit',
    title: '数量',
    width: 168,
    align: 'center',
    headerAlign: 'center',
    editRender: {
      name: 'InventoryQtyUnitCell',
      props: {
        qtyField: 'itemQuantity',
        unitField: 'selectedBandKind',
        onUnitChange: (row: ReturnPreviewRow) => {
          handleReturnToSupplierUnitBandChanged(row);
        },
      },
    },
  },
  {
    field: 'price',
    title: '单价',
    width: 120,
    align: 'right',
    headerAlign: 'center',
    cellRender: {
      name: 'InventoryUnitPriceCell',
      props: {
        priceField: 'price',
        unitField: 'selectedBandKind',
      },
    },
  },
  {
    field: 'totalPrice',
    title: '总金额',
    width: 112,
    align: 'right',
    headerAlign: 'center',
    cellRender: {
      name: 'InventoryTotalAmountCell',
      props: {
        amountField: 'totalPrice',
      },
    },
  },
  {
    field: 'lotNumber',
    title: '批号',
    width: 120,
    editRender: { name: 'InventoryPersistElInput', props: { maxlength: 64, clearable: true } },
    showOverflow: true,
  },
  {
    field: 'traceNo',
    title: '追溯码',
    minWidth: 140,
    editRender: { name: 'InventoryTraceNoCell', props: { maxlength: 512, clearable: true } },
  },
  {
    field: 'reason',
    title: '退货原因',
    minWidth: 120,
    editRender: { name: 'InventoryPersistElInput', props: { maxlength: 200, clearable: true } },
    showOverflow: true,
  },
  ...buildInvDocLineLocationStoreColumns({
    sourceStoreOptions,
    purposeStoreOptions,
    sourceVisible: sourceStoreColumnVisible,
    purposeVisible: computed(() => false),
    mode: 'source-readonly-only',
  }),
  {
    field: 'remake',
    title: '备注',
    minWidth: 120,
    editRender: { name: 'InventoryPersistElInput', props: { maxlength: 200, clearable: true } },
    showOverflow: true,
  },
  {
    slots: { default: 'action' },
    title: '操作',
    align: 'center',
    fixed: 'right',
    field: 'action',
    width: 88,
  },
  ];
}

const gridOptions: VxeGridProps<ReturnPreviewRow> = reactive({
  autoResize: true,
  height: '100%',
  border: true,
  stripe: true,
  showOverflow: true,
  size: 'medium',
  keepSource: true,
  columnConfig: { resizable: true },
  data: [],
  editConfig: {
    enabled: true,
    trigger: 'click',
    mode: 'row',
    autoClear: false,
    beforeEditMethod: () => linesGridEditable.value,
  },
  columns: buildReturnToSupplierColumns(),
  pagerConfig: { enabled: false },
});

const RETURN_TO_SUPPLIER_EDITABLE_COLUMN_FIELDS = new Set([
  '_qtyUnit',
  'lotNumber',
  'reason',
  'remake',
  'traceNo',
]);

const RETURN_TO_SUPPLIER_EDIT_FIELD_ORDER = [
  '_qtyUnit',
  'lotNumber',
  'traceNo',
  'reason',
  'remake',
] as const;

type ReturnToSupplierEditField = (typeof RETURN_TO_SUPPLIER_EDIT_FIELD_ORDER)[number];

const RETURN_TO_SUPPLIER_VERTICAL_NAV_FIELDS = new Set<ReturnToSupplierEditField>([
  '_qtyUnit',
  'lotNumber',
  'reason',
  'remake',
  'traceNo',
]);

const returnToSupplierGridKeyboardRef = ref<HTMLElement | null>(null);

const [Grid, gridApi] = useVbenVxeGrid<ReturnPreviewRow>({
  gridOptions,
  gridEvents: {
    cellClick: (params: { column?: { field?: string; type?: string }; row: ReturnPreviewRow }) =>
      returnToSupplierGridEdit.onCellClick(params),
    editClosed(params: { row: ReturnPreviewRow }) {
      returnToSupplierGridEdit.syncRowFormMode(params.row);
      // —— 数量改完后按当前计量带单价重算行金额（草稿预览，权威以后端写价为准）。——
      recalcReturnToSupplierLineTotal(params.row);
    },
  },
  class: 'min-h-0 flex-1 !rounded-none !bg-transparent shadow-none',
  gridClass: '!p-0',
});
bindInvDocCompactColumns({
  getBaseColumns: () => buildReturnToSupplierColumns(),
  gridOptions,
  getGrid: () =>
    gridApi?.grid as { loadColumn?: (cols: VxeGridPropTypes.Column[]) => void } | null | undefined,
});

watch(storeColumnsLayoutRevision, () => {
  const next = buildReturnToSupplierColumns();
  gridOptions.columns = next;
  reloadInvDocGridColumns(gridApi, next);
});

returnToSupplierGridEdit = useInventoryDocGridEdit<ReturnPreviewRow>({
  getGridApi: () => gridApi ?? null,
  gridWrapRef: returnToSupplierGridKeyboardRef,
  documentEditable: () => linesGridEditable.value,
  collectRows: collectGridRows,
  config: {
    rowKey: (row) => row.id,
    productField: 'productName',
    editFieldOrder: RETURN_TO_SUPPLIER_EDIT_FIELD_ORDER,
    editableFields: RETURN_TO_SUPPLIER_EDITABLE_COLUMN_FIELDS,
    verticalNavFields: RETURN_TO_SUPPLIER_VERTICAL_NAV_FIELDS,
    firstFillFieldAfterPick: '_qtyUnit',
    hasProduct: (row) => isPresentItemId(row.itemId),
    isRowComplete: isReturnToSupplierRowComplete,
  },
});

function patchReturnToSupplierGridEditConfig() {
  const patched = returnToSupplierGridEdit.patchGridOptions({
    ...(gridOptions as Record<string, unknown>),
    editConfig: {
      ...(gridOptions.editConfig as Record<string, unknown>),
      enabled: linesGridEditable.value,
      beforeEditMethod: () => linesGridEditable.value,
    },
  });
  Object.assign(gridOptions, patched);
}

watch(
  () => linesGridEditable.value,
  (editable) => {
    patchReturnToSupplierGridEditConfig();
    void nextTick(() => {
      if (!editable) {
        returnToSupplierGridEdit.resetFormMode();
        if (!documentEditable.value) {
          returnToSupplierGridEdit.clearGridEdit();
        }
      }
    });
  },
  { immediate: true },
);

/** 选择 HIS 供应商时按对照表回填 ent_id（202 上传） */
watch(
  () => supplierId.value,
  (id) => {
    void hydrateMsfxSupplierEntFromMap(id);
  },
);

async function hydrateMsfxSupplierEntFromMap(rawId: string | number | undefined | null) {
  const id = String(rawId ?? '').trim();
  if (!id) {
    msfxSupplierEntId.value = '';
    msfxSupplierEntName.value = '';
    return;
  }
  if (msfxSupplierEntId.value.trim() === id) {
    msfxSupplierEntId.value = '';
    msfxSupplierEntName.value = '';
  }
  try {
    const res = await getMsfxSupplierMapBySupplierIdApi({ supplierId: id });
    const ent = String(res.data?.msfxEntId ?? '').trim();
    if (ent && ent !== id) {
      msfxSupplierEntId.value = ent;
      const name = String(res.data?.msfxEntName ?? '').trim();
      msfxSupplierEntName.value =
        name && name !== ent ? name : String(res.data?.supplierName ?? '').trim();
    } else {
      msfxSupplierEntId.value = '';
      msfxSupplierEntName.value = '';
    }
  } catch {
    // 模块未启用：忽略
  }
}

function collectGridRows(): ReturnPreviewRow[] {
  const g = gridApi?.grid as null | { getFullData?: () => ReturnPreviewRow[] };
  return g?.getFullData?.() ?? [];
}

/** 明细行退货金额合计（页脚展示；进价侧展示刻度） */
const documentAmountSummaryItems = computed(() => {
  void linesAmountRevision.value;
  const amounts: Array<number | string> = [];
  // 仅汇总已选品明细的行金额
  for (const row of collectGridRows()) {
    if (!isPresentItemId(row.itemId)) continue;
    const raw = String(row.totalPrice ?? '').trim();
    if (!raw) continue;
    amounts.push(raw);
  }
  if (amounts.length === 0) return [];
  return [{ label: '退货金额', value: formatPurchaseMoneyDisplay(sumMoneyThenSettle(amounts)) }];
});

/** 页脚合计：财务审批深链优先；否则展示当前明细合计 */
const amountSummaryBarItems = computed(() => {
  if (showFinanceApprovalSummary.value) {
    return financeApprovalSummaryItems.value;
  }
  return documentAmountSummaryItems.value;
});

const traceScanBridgeRef = ref<InstanceType<typeof InvDocTraceScanBridge> | null>(null);

/** 打开批量追溯码扫码弹窗 */
function handleOpenTraceScan(): void {
  traceScanBridgeRef.value?.open(collectGridRows());
}

function resetDetailForCreate() {
  headerBusNo.value = undefined;
  originalBusNo.value = undefined;
  detailStatusEnum.value = undefined;
  supplierId.value = undefined;
  sourceLocationId.value = undefined;
  purposeLocationId.value = undefined;
  initHeadApplyTimeFromContext();
  clearInventoryHeadFormValidation(headFormRef.value);
  returnToSupplierGridEdit.resetFormMode();
  void nextTick(() => {
    gridApi?.grid?.loadData([]);
    patchReturnToSupplierGridEditConfig();
    bumpLinesAmountRevision();
  });
}

async function loadDetail(busNo: string, loadGen?: number) {
  returnToSupplierGridEdit.resetFormMode();
  returnToSupplierGridEdit.clearGridEdit();
  try {
    const res = await getReturnToSupplierDetailApi({ busNo });
    if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
    const data = res.data;
    if (!data?.busNo) {
      ElMessage.warning('未获取到退货单详情');
      return;
    }
    headerBusNo.value = data.busNo;
    originalBusNo.value = data.originalBusNo ?? undefined;
    detailStatusEnum.value = normalizeStockOutStatusSort(data.statusEnum);
    sourceLocationId.value = preserveApiIdForRequest(data.sourceLocationId) ?? undefined;
    purposeLocationId.value =
      preserveApiIdForRequest(data.purposeLocationId ?? data.sourceLocationId) ?? undefined;
    await reloadStoreOptionsForWarehouse(sourceLocationId.value, 'source');
    if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
    supplierId.value = data.supplierId ?? undefined;

    let headOt = '';
    for (const ln of data.lines ?? []) {
      const o = ln.occurrenceTime;
      if (o !== undefined && o !== null && String(o).trim() !== '') {
        headOt = String(o).trim();
        break;
      }
    }
    headApplyTime.value = headOt
      ? headOt.includes('T')
        ? headOt.replace('T', ' ')
        : headOt
      : formatDateTime(new Date());

    const gridRows = (data.lines ?? []).map((ln, i) => mapDetailLineToGrid(ln, i));
    noteDetailLinesHaveStores(gridRows);
    await nextTick();
    if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
    const nextCols = buildReturnToSupplierColumns();
    gridOptions.columns = nextCols;
    reloadInvDocGridColumns(gridApi, nextCols);
    gridApi?.grid?.loadData(gridRows);
    patchReturnToSupplierGridEditConfig();
    bumpLinesAmountRevision();
  } catch {
    if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
    void nextTick(() => {
      if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
      gridApi?.grid?.loadData([]);
      patchReturnToSupplierGridEditConfig();
      bumpLinesAmountRevision();
    });
  }
}

function buildLinesPayload(rows: ReturnPreviewRow[]): ReturnToSupplierLineDto[] {
  return rows.map((r) => {
    const persisted = persistDisplayQtyAsSplitForBands({
      bands: r.unitBands ?? [],
      displayQty: r.itemQuantity,
      legacyUnitCode: r.unitCode,
      selectedBandKind: r.selectedBandKind,
    });
    const unitCode =
      String(r.inboundPersistedUnitCode ?? '').trim() ||
      resolveInboundLinePersistUnitCodeForBands({
        bands: r.unitBands ?? [],
        legacyUnitCode: r.unitCode,
        selectedBandKind: r.selectedBandKind,
      }) ||
      String(r.unitCode ?? '').trim();
    const itemIdRaw = r.itemId;
    const itemId =
      itemIdRaw === undefined || itemIdRaw === null || String(itemIdRaw).trim() === ''
        ? undefined
        : (itemIdRaw as number | string);
    return {
      itemTable: r.itemTable,
      itemId,
      itemQuantity: persisted.itemQuantity,
      unitCode: unitCode || undefined,
      lotNumber: String(r.lotNumber ?? '').trim() || undefined,
      traceNo: String(r.traceNo ?? '').trim(),
      occurrenceTime: resolveOccurrenceTimeForApi(),
      reason: String(r.reason ?? '').trim() || undefined,
      remake: String(r.remake ?? '').trim() || undefined,
      ...packInvDocLineLocationStoresForApi(r),
    };
  });
}

function validateBeforeSave(rows: ReturnPreviewRow[]): boolean {
  if (!isSpecificInventoryLocationId(sourceLocationId.value)) {
    warnInventoryLocationRequired('warehouse');
    return false;
  }
  if (!hasLinkedUpstream.value) {
    warnInventoryDocRestriction(INV_DOC_UPSTREAM_HINT.returnToSupplier);
    return false;
  }
  if (rows.length === 0) {
    ElMessage.warning('请至少添加一行退货明细');
    return false;
  }
  for (const [i, r] of rows.entries()) {
    if (!String(r.itemTable ?? '').trim() || !isPresentItemId(r.itemId)) {
      ElMessage.warning(`第 ${i + 1} 行请选择项目`);
      return false;
    }
    const qty = Number(r.itemQuantity);
    if (!Number.isFinite(qty) || qty <= 0) {
      ElMessage.warning(`第 ${i + 1} 行数量须大于 0`);
      return false;
    }
    if (!String(r.unitCode ?? '').trim()) {
      ElMessage.warning(`第 ${i + 1} 行单位不能为空`);
      return false;
    }
    if (!canConvertDisplayQtyToSplitForBands(r.unitBands ?? [], qty, r.selectedBandKind)) {
      ElMessage.warning(`第 ${i + 1} 行数量与单位无法换算，请检查产品单位维护`);
      return false;
    }
  }
  return true;
}

function resolvePurposeLocationIdForApi(): number | string {
  return (purposeLocationId.value ?? sourceLocationId.value) as number | string;
}

async function persistReturnToSupplier(): Promise<string | undefined> {
  if (!documentEditable.value) {
    ElMessage.warning('当前状态不允许修改');
    return undefined;
  }
  const rows = collectGridRows();
  if (!validateBeforeSave(rows)) return undefined;

  saving.value = true;
  try {
    const lines = buildLinesPayload(rows);
    const common = {
      sourceLocationId: sourceLocationId.value as number | string,
      purposeLocationId: resolvePurposeLocationIdForApi(),
      purposeTypeEnum: WHS_RT_LOCATION_TYPE_CABINET,
      categoryEnum: WHS_RT_CATEGORY_STOCK,
      supplierId:
        supplierId.value === undefined ||
        supplierId.value === null ||
        String(supplierId.value) === ''
          ? undefined
          : (supplierId.value as number | string),
      lines,
    };

    if (headerBusNo.value) {
      await updateReturnToSupplierApi({
        busNo: headerBusNo.value,
        ...common,
      });
      ElMessage.success('保存成功');
      await loadDetail(headerBusNo.value);
      emit('documentSaved', { busNo: headerBusNo.value });
      return headerBusNo.value;
    }

    const res = await createReturnToSupplierApi({
      originalBusNo: originalBusNo.value!.trim(),
      ...common,
    });
    const no = res.data?.busNo;
    ElMessage.success('新建成功');
    if (no) {
      headerBusNo.value = no;
      detailStatusEnum.value = normalizeStockOutStatusSort(res.data?.statusEnum) ?? 1;
      await loadDetail(no);
    }
    emit('documentSaved', { busNo: no });
    return no;
  } catch {
    return undefined;
  } finally {
    saving.value = false;
  }
}

/** 落库成功后清 session 草稿缓存 */
function clearDraftPersistAfterSave(busNo?: string) {
  clearInvDocDraftCacheAfterSave({
    scene: INV_DOC_DRAFT_SCENE.warehouseReturnToSupplier,
    clientDraftId: props.clientDraftId,
    busNo,
  });
  parentSync.clearDraftSnap();
}

async function handleSaveDoc() {
  const no = await persistReturnToSupplier();
  if (!no) return;
  clearDraftPersistAfterSave(no);
}

async function handleSaveAndSubmitDoc() {
  const no = await persistReturnToSupplier();
  if (!no) return;
  clearDraftPersistAfterSave(no);
  await handleSubmitApproval();
}

async function handleRemoveDoc() {
  if (isNewDraft.value) {
    try {
      await ElMessageBox.confirm('确认放弃该草稿？', '提示', { type: 'warning' });
    } catch {
      return;
    }
    clearInvDocDraftCacheAfterSave({
      scene: INV_DOC_DRAFT_SCENE.warehouseReturnToSupplier,
      clientDraftId: props.clientDraftId,
    });
    parentSync.discardDraftSession();
    resetDetailForCreate();
    emit('documentRemoved');
    return;
  }
  const no = headerBusNo.value;
  if (!no) return;
  if (!isStockOutDocumentRemovableStatus(detailStatusEnum.value)) {
    ElMessage.warning('仅待审核、驳回、已撤回单据可删除');
    return;
  }
  try {
    await ElMessageBox.confirm('确认删除整张退货单？', '提示', { type: 'warning' });
  } catch {
    return;
  }
  try {
    await removeReturnToSupplierApi({ busNo: no });
    clearInvDocDraftCacheAfterSave({
      scene: INV_DOC_DRAFT_SCENE.warehouseReturnToSupplier,
      busNo: no,
    });
    parentSync.clearDraftSnap();
    ElMessage.success('已删除');
    resetDetailForCreate();
    emit('documentRemoved');
  } catch {
    /* 拦截器已提示 */
  }
}

async function handleSubmitApproval() {
  const no = headerBusNo.value;
  if (!no) return;
  try {
    const res = await submitReturnToSupplierApprovalApi({
      busNo: no,
      applyClock: resolveApplyClockForSubmit(),
    });
    if (res.data?.statusEnum !== undefined && res.data.statusEnum !== null) {
      detailStatusEnum.value = normalizeStockOutStatusSort(res.data.statusEnum);
    }
    ElMessage.success('已提交审批');
    await loadDetail(no);
    emit('documentSaved', { busNo: no });
  } catch {
    /* handled */
  }
}

async function handleWithdraw() {
  const no = headerBusNo.value;
  if (!no) return;
  try {
    const res = await withdrawReturnToSupplierApprovalApi({ busNo: no });
    if (res.data?.statusEnum !== undefined && res.data.statusEnum !== null) {
      detailStatusEnum.value = normalizeStockOutStatusSort(res.data.statusEnum);
    }
    ElMessage.success('已撤回');
    await loadDetail(no);
    emit('documentSaved', { busNo: no });
  } catch {
    /* handled */
  }
}

function resolveAgreeMessage(res: unknown, fallback: string): string {
  const msg = (res as { message?: string } | undefined)?.message?.trim();
  return msg || fallback;
}

async function handleApprove() {
  const no = headerBusNo.value;
  if (!no) return;
  try {
    const res = await agreeReturnToSupplierApi({
      busNo: no,
    });
    const message = resolveAgreeMessage(res, '审批同意');
    if (message.includes('EX-OPP-207')) {
      ElMessage.warning(message);
    } else {
      ElMessage.success(message);
    }
    await loadDetail(no);
    emit('documentSaved', { busNo: no });
  } catch (error: unknown) {
    const msg = String((error as { message?: string })?.message ?? '');
    if (msg.includes('EX-OPP-207')) {
      ElMessage.warning(msg);
      await loadDetail(no);
      emit('documentSaved', { busNo: no });
    }
  }
}

async function handleReject() {
  const no = headerBusNo.value;
  if (!no) return;
  try {
    const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputPattern: /\S+/,
      inputErrorMessage: '原因不能为空',
    });
    await rejectReturnToSupplierApi({
      busNo: no,
      rejectReason: value,
    });
    ElMessage.success('已驳回');
    await loadDetail(no);
    emit('documentSaved', { busNo: no });
  } catch (e) {
    if (e === 'cancel') return;
  }
}

/** 解析下拉选项展示名 */
function resolvePrintOptionLabel(options: ApiOptionItem[] | undefined, value: unknown): string {
  const key = String(value ?? '').trim();
  if (!key) return '';
  const hit = options?.find((item) => String(item.value ?? '') === key);
  return String(hit?.label ?? '').trim();
}

/** 解析药库位置展示名 */
function resolvePrintWarehouseName(value: unknown): string {
  const key = String(value ?? '').trim();
  if (!key) return '';
  const hit = (props.warehouseOptions ?? []).find((row) => String(row.locationId ?? '') === key);
  return String(hit?.displayName ?? hit?.locationId ?? '').trim();
}

/** 明细行当前计量单位展示文案 */
function resolveReturnPrintUnitLabel(row: ReturnPreviewRow): string {
  const kind = String(row.selectedBandKind ?? '').trim();
  const byKind = row.unitList?.find((item) => String(item.value ?? '') === kind);
  if (byKind) {
    return String(byKind.label ?? '').trim();
  }
  return String(row.unitCodeDictText ?? row.unitCode ?? '').trim();
}

/** 打印或预览退供应商单 */
async function handlePrint(payload?: { preview?: boolean }) {
  const busNo = String(headerBusNo.value ?? '').trim();
  if (!busNo) {
    ElMessage.warning('请先保存单据后再打印');
    return;
  }
  const productRows = collectGridRows().filter((row) => isPresentItemId(row.itemId));
  if (productRows.length === 0) {
    ElMessage.warning('没有可打印的明细');
    return;
  }

  const warehouseName = resolvePrintWarehouseName(sourceLocationId.value);
  const supplierText = resolvePrintOptionLabel(props.supplierOptions, supplierId.value);
  const documentTitle = buildInvDocumentTitle(warehouseName, '退供应商单');
  // 打印制单时间取侧栏单据实际审批时间，禁止用单头缺省「当前时刻」冒充
  const applyTimeText = resolveInvDocPrintApplyTimeText({
    queueCardRow: props.queueCardRow as null | Record<string, unknown>,
  });

  // 按当前网格展示值组装退货明细（列对齐流转单，保留退货原因）
  const lineRows = productRows.map((row) => {
    const pick =
      row.medicinePick && typeof row.medicinePick === 'object'
        ? (row.medicinePick as Record<string, unknown>)
        : undefined;
    return {
      productBusNo: resolveInvPrintProductBusNo(row as unknown as Record<string, unknown>),
      productName: String(row.productName ?? '').trim(),
      specText: String(pick?.specification ?? pick?.spec ?? '').trim(),
      manufacturerText: String(pick?.manufacturer ?? '').trim(),
      qty: row.itemQuantity,
      unitLabel: resolveReturnPrintUnitLabel(row),
      unitPrice: row.price,
      amount: row.totalPrice,
      lotNumber: String(row.lotNumber ?? '').trim(),
      expiryDate: String(pick?.expiryDate ?? pick?.endTime ?? '')
        .trim()
        .slice(0, 10),
      reasonText: String(row.reason ?? '').trim(),
    };
  });

  const preparedByName = resolveInvDocPreparedByName(
    props.queueCardRow as null | Record<string, unknown>,
  );
  const approvedByName = resolveInvDocApprovedByName(
    props.queueCardRow as null | Record<string, unknown>,
  );
  const totalAmountText =
    documentAmountSummaryItems.value[0]?.value ??
    formatPurchaseMoneyDisplay(sumMoneyThenSettle(productRows.map((r) => r.totalPrice ?? 0)));
  await printInvDocument({
    family: 'return',
    source: {
      hospitalName: resolvePrintHospitalName(),
      documentTitle,
      docNo: busNo,
      applyTimeText,
      itemTypeText: '',
      sourceLocationText: warehouseName,
      supplierText,
      linkDocText: String(originalBusNo.value ?? '').trim(),
      destLocationText: '',
      invoiceNoText: '',
      lineRows,
      totalAmountText,
      preparedByName,
      approvedByName,
    },
    bizRef: { busNo, docKind: 'return-to-supplier' },
    jobName: documentTitle,
    preview: payload?.preview === true,
  });
}

async function addItem() {
  if (!documentEditable.value) return;
  const headFields = ['sourceLocationId'];
  if (!(await validateInventoryHeadFormFields(headFormRef.value, headFields))) {
    return;
  }
  if (!hasLinkedUpstream.value) {
    warnInventoryDocRestriction(INV_DOC_UPSTREAM_HINT.returnToSupplier);
    return;
  }
  ElMessage.warning('请通过「从进货单选择」调整明细，不支持手工添加行');
}

async function deleteItem(row: 'select' | ReturnPreviewRow) {
  if (!linesGridEditable.value) return;
  const $grid = gridApi?.grid;
  if (!$grid) return;
  const checked = $grid.getCheckboxRecords() as ReturnPreviewRow[];
  if (row === 'select' && checked.length === 0) return;
  await $grid.remove(row === 'select' ? checked : row);
  bumpLinesAmountRevision();
}

async function openUpstreamPicker() {
  // 弹窗内筛选药库，不在单头强制先选（对齐进货单「从订货单选择」）
  linkInboundQueryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    warehouseId: INV_ALL_LOCATIONS_FILTER_ID,
  };
  linkInboundRecords.value = [];
  linkInboundTotal.value = 0;
  linkInboundVisible.value = true;
}

async function openLinkInboundDialog() {
  if (!canEditOriginalBusNo.value) {
    ElMessage.warning('当前单据不可关联进货单');
    return;
  }
  await openUpstreamPicker();
}

/** 关联进货单弹窗：查询 */
function handleLinkInboundQuery(params: Record<string, unknown>) {
  Object.assign(linkInboundQueryParams.value, params);
  linkInboundQueryParams.value.warehouseId = normalizeLinkInboundWarehouseId(
    linkInboundQueryParams.value.warehouseId,
  );
  linkInboundQueryParams.value.pageNo = 1;
  void fetchLinkableGoodsReceipts();
}

/** 关联进货单弹窗：重置 */
function handleLinkInboundReset() {
  linkInboundQueryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    warehouseId: INV_ALL_LOCATIONS_FILTER_ID,
  };
  void fetchLinkableGoodsReceipts();
}

/** 关联进货单弹窗：分页 */
function handleLinkInboundPagination(pagination: { limit: number; page: number }) {
  linkInboundQueryParams.value.pageNo = pagination.page;
  linkInboundQueryParams.value.pageSize = pagination.limit;
  void fetchLinkableGoodsReceipts();
}

async function fetchLinkableGoodsReceipts() {
  linkInboundQueryParams.value.warehouseId = normalizeLinkInboundWarehouseId(
    linkInboundQueryParams.value.warehouseId,
  );
  linkInboundLoading.value = true;
  try {
    const res = await pageLinkableGoodsReceiptsApi({
      sourceLocationId: resolveLinkInboundSourceLocationId(),
      keyword: String(linkInboundQueryParams.value.keyword ?? '').trim() || undefined,
      pageNo: linkInboundQueryParams.value.pageNo,
      pageSize: linkInboundQueryParams.value.pageSize,
    });
    const { content, totalCount } = parsePagedRowsFromApiData<LinkableGoodsReceiptListRowDto>(
      res.data,
    );
    linkInboundRecords.value = content;
    linkInboundTotal.value = totalCount;
  } catch {
    linkInboundRecords.value = [];
    linkInboundTotal.value = 0;
  } finally {
    linkInboundLoading.value = false;
  }
}

async function applyLinkableInbound(row: LinkableGoodsReceiptListRowDto) {
  if (!props.isDraftOrder) {
    emit('createFromUpstream', row);
    return;
  }
  await applyLinkableInboundToDraft(row);
}

/**
 * 将可关联进货单明细写入当前退供草稿（源货位对齐进货目的货位）。
 */
async function applyLinkableInboundToDraft(row: LinkableGoodsReceiptListRowDto) {
  const busNo = String(row.busNo ?? '').trim();
  if (!busNo) return;
  try {
    const res = await getLinkableGoodsReceiptDetailApi({
      busNo,
      excludeReturnBusNo: headerBusNo.value,
    });
    const data = res.data;
    if (!data?.lines?.length && !data?.originalBusNo && !data?.goodsReceiptBusNo) {
      ElMessage.warning('未获取到可退明细');
      return;
    }
    originalBusNo.value = data.originalBusNo ?? data.goodsReceiptBusNo ?? busNo;
    if (data.sourceLocationId) {
      sourceLocationId.value = data.sourceLocationId;
      purposeLocationId.value = data.purposeLocationId ?? data.sourceLocationId;
    }
    if (data.supplierId !== undefined && data.supplierId !== null) {
      supplierId.value = data.supplierId;
    }
    const gridRows = (data.lines ?? []).map((ln, i) => mapReturnableInboundLineToGrid(ln, i));
    returnToSupplierGridEdit.resetFormMode();
    void nextTick(() => {
      gridApi?.grid?.loadData(gridRows);
      patchReturnToSupplierGridEditConfig();
      bumpLinesAmountRevision();
    });
    linkInboundVisible.value = false;
    ElMessage.success('已带入可退明细，请核对数量后保存');
  } catch {
    /* handled */
  }
}

const linkInboundButtonLabel = computed(() =>
  hasLinkedUpstream.value && props.isDraftOrder ? '更换进货单' : '从进货单选择',
);

defineExpose({
  applyLinkableInboundToDraft,
  openUpstreamPicker,
});

interface ReturnToSupplierDraftSnap {
  originalBusNo?: string;
  sourceLocationId?: number | string;
  purposeLocationId?: number | string;
  supplierId?: number | string;
  headApplyTime: string;
  rows: ReturnPreviewRow[];
}

const parentSync = useInvDocParentSyncSession<ReturnToSupplierDraftSnap>({
  scene: INV_DOC_DRAFT_SCENE.warehouseReturnToSupplier,
  getDocKey: () => {
    const draftId = String(props.clientDraftId ?? '').trim();
    if (props.isDraftOrder && draftId) return draftId;
    return String(props.busNo ?? headerBusNo.value ?? '').trim() || undefined;
  },
  getCardMeta: () => ({
    statusEnum_enumText: '编辑中',
    applyTime: headApplyTime.value,
  }),
});

/** 拍摄当前主区草稿快照（侧栏切单 / 落盘共用） */
function captureReturnToSupplierDraftSnap(): ReturnToSupplierDraftSnap {
  return {
    originalBusNo: originalBusNo.value,
    sourceLocationId: sourceLocationId.value,
    purposeLocationId: purposeLocationId.value,
    supplierId: supplierId.value,
    headApplyTime: headApplyTime.value,
    rows: collectGridRows().map((r) => ({ ...r })),
  };
}

/** 侧栏切单：缓存/恢复本地草稿，避免已落库明细污染新建单 */
async function syncFromParentContext() {
  await parentSync.syncFromParentContext(
    { isDraftOrder: Boolean(props.isDraftOrder), parentBusNo: props.busNo },
    {
      getLocalPersistedBusNo: () => headerBusNo.value,
      captureDraft: captureReturnToSupplierDraftSnap,
      restoreDraft: async (snap) => {
        headerBusNo.value = undefined;
        detailStatusEnum.value = undefined;
        originalBusNo.value = snap.originalBusNo;
        sourceLocationId.value = snap.sourceLocationId;
        purposeLocationId.value = snap.purposeLocationId;
        supplierId.value = snap.supplierId;
        headApplyTime.value = snap.headApplyTime;
        returnToSupplierGridEdit.resetFormMode();
        await nextTick();
        gridApi?.grid?.loadData(snap.rows);
        patchReturnToSupplierGridEditConfig();
        bumpLinesAmountRevision();
      },
      resetForCreate: () => {
        resetDetailForCreate();
      },
      loadByBusNo: async (busNo, gen) => {
        await loadDetail(busNo, gen);
      },
    },
  );
}
/** 切菜单 / KeepAlive 停用前把未保存草稿写入 sessionStorage */
function flushReturnToSupplierDraftPersist(): void {
  parentSync.flushPersist({
    getLocalPersistedBusNo: () => headerBusNo.value,
    captureDraft: captureReturnToSupplierDraftSnap,
  });
}

onBeforeUnmount(() => {
  flushReturnToSupplierDraftPersist();
});

onDeactivated(() => {
  flushReturnToSupplierDraftPersist();
});

watch(
  () => props.resetKey,
  () => {
    parentSync.discardDraftSession();
  },
);

watch(
  () => [props.busNo, props.isDraftOrder, props.resetKey, props.clientDraftId] as const,
  () => {
    void syncFromParentContext();
  },
  { immediate: true },
);

watch(
  () => props.applyTime,
  (v) => {
    if (!props.isDraftOrder && headerBusNo.value) return;
    const s = String(v ?? '').trim();
    if (!s) return;
    headApplyTime.value = s.includes('T') ? s.replace('T', ' ') : s;
  },
);
</script>

<template>
  <div class="return-to-supplier-main-pane flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden">
    <InvMainShell>
      <template v-if="!showWelcomeEmpty" #actionBar>
        <div class="flex w-full flex-wrap items-center justify-end gap-2">
          <InvDocActions
            require-finance-approval-role
            v-bind="docActionFlags"
            @approve="handleApprove"
            @print="handlePrint"
            @reject="handleReject"
            @remove-doc="handleRemoveDoc"
            @save="handleSaveDoc"
            @save-and-submit="handleSaveAndSubmitDoc"
            @submit-approval="handleSubmitApproval"
            @withdraw="handleWithdraw"
          />
        </div>
      </template>

      <div
        v-if="showWelcomeEmpty"
        class="flex min-h-0 flex-1 flex-col items-center justify-center px-4 py-12"
      >
        <ElEmpty :image-size="96" :description="INV_DOC_UPSTREAM_WELCOME.returnToSupplier">
          <InvPrimaryBtn label="从进货单新建" @click="openUpstreamPicker" />
        </ElEmpty>
      </div>

      <div
        v-else
        class="flex min-h-0 flex-1 flex-col gap-2 overflow-hidden px-2 pt-2"
        @mousedown="returnToSupplierGridEdit.onSurfaceMouseDown"
      >
        <div class="shrink-0">
          <div class="inv-doc-head-meta">
            <SectionTitle title="退货单信息" class="min-w-0" />
            <div class="inv-doc-head-meta__right">
              <div class="inv-doc-head-msfx">
                <MsfxUploadStatusBar
                  :bus-no="headerBusNo"
                  :his-scene-enum="MSFX_HIS_SCENE.SUPPLIER_RETURN"
                  v-model:supplier-ent-id="msfxSupplierEntId"
                  :supplier-ent-name="msfxSupplierEntName"
                  :bill-time="headApplyTime"
                />
              </div>
              <div class="inv-doc-head-status">
                <span class="text-xs" style="color: var(--el-text-color-regular)">状态</span>
                <span class="text-sm" style="color: var(--el-text-color-primary)">{{
                  headerStatusText || '—'
                }}</span>
              </div>
            </div>
          </div>
          <ElForm
            ref="headFormRef"
            :model="headFormModel"
            :rules="headFormRules"
            label-width="96px"
            class="compact-head-form return-to-supplier-head-form mt-1"
          >
            <div
              class="grid grid-cols-1 gap-x-4 gap-y-2 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-5"
            >
              <ElFormItem label="单据号">
                <ElInput :model-value="headerBusNo ?? ''" disabled placeholder="保存后生成" />
              </ElFormItem>
              <ElFormItem label="药库" prop="sourceLocationId">
                <ElSelect
                  v-model="sourceLocationId"
                  placeholder="退货源药库"
                  class="w-full"
                  filterable
                  clearable
                  :disabled="!documentEditable"
                  @change="purposeLocationId = sourceLocationId"
                >
                  <ElOption
                    v-for="w in warehouseOptions"
                    :key="String(w.locationId)"
                    :label="w.displayName ?? String(w.locationId)"
                    :value="w.locationId"
                  />
                </ElSelect>
              </ElFormItem>
              <ElFormItem label="供应商">
                <ElSelect
                  v-model="supplierId"
                  placeholder="请选择供应商（支持拼音）"
                  class="w-full"
                  filterable
                  clearable
                  :disabled="!documentEditable"
                  :filter-method="filterSupplierOptions"
                  @visible-change="onSupplierSelectVisibleChange"
                >
                  <ElOption
                    v-for="s in displayedSupplierOptions"
                    :key="String(s.value)"
                    :label="s.label"
                    :value="s.value"
                  />
                </ElSelect>
              </ElFormItem>
              <ElFormItem label="制单时间">
                <ElDatePicker
                  v-model="headApplyTime"
                  class="w-full"
                  type="datetime"
                  value-format="YYYY-MM-DD HH:mm:ss"
                  format="YYYY-MM-DD HH:mm:ss"
                  placeholder="选择时间"
                  :disabled="!documentEditable"
                />
              </ElFormItem>
              <div class="inv-doc-head-link-wrap">
                <ElFormItem label="原进货单" class="inv-doc-head-link-field">
                  <ElInput
                    :model-value="originalBusNo ?? ''"
                    class="w-full"
                    readonly
                    disabled
                    placeholder="请通过「从进货单选择」关联"
                  />
                </ElFormItem>
                <ElButton
                  link
                  type="primary"
                  class="inv-doc-head-link-action"
                  :disabled="!canEditOriginalBusNo"
                  @click="openLinkInboundDialog"
                >
                  {{ linkInboundButtonLabel }}
                </ElButton>
              </div>
            </div>
          </ElForm>
        </div>

        <ElAlert
          v-if="documentEditable && !hasLinkedUpstream"
          type="warning"
          :closable="false"
          show-icon
          class="shrink-0"
          :title="INV_DOC_UPSTREAM_HINT.returnToSupplier"
        />

        <div
          ref="returnToSupplierGridKeyboardRef"
          class="return-to-supplier-main-pane__grid-wrap flex min-h-0 min-w-0 flex-1 flex-col"
          @keydown.capture="returnToSupplierGridEdit.onGridKeydown"
        >
          <Grid class="min-h-0 flex-1">
            <template #toolbar-actions>
              <InvDocGridToolbar
                v-if="linesGridEditable"
                :show-add="false"
                show-trace-scan
                @delete-selected="deleteItem('select')"
                @trace-scan="handleOpenTraceScan"
              />
            </template>
            <template #action="{ row }">
              <ElButton
                v-if="linesGridEditable"
                type="danger"
                text
                @click="deleteItem(row as ReturnPreviewRow)"
              >
                <Trash2 class="size-4" />
                删除
              </ElButton>
            </template>
          </Grid>
        </div>
      </div>
      <InvDocAmountSummaryBar
        v-if="amountSummaryBarItems.length > 0"
        :items="amountSummaryBarItems"
      />
    </InvMainShell>

    <InvDocLinkPickerDialog
      v-model="linkInboundVisible"
      title="选择已同意的药库进货单"
      :table-data="linkInboundRecords"
      :loading="linkInboundLoading"
      :total="linkInboundTotal"
      :query-params="linkInboundQueryParams"
      :form-items="linkInboundFormItems"
      :table-columns="linkInboundTableColumns"
      :location-options="warehouseOptions"
      keyword-placeholder="进货单号/关键字"
      @opened="fetchLinkableGoodsReceipts"
      @query="handleLinkInboundQuery"
      @reset="handleLinkInboundReset"
      @pagination="handleLinkInboundPagination"
      @select="(row) => applyLinkableInbound(row as LinkableGoodsReceiptListRowDto)"
    >
      <template #applyTime="{ row }">
        {{
          (() => {
            const r = row as LinkableGoodsReceiptListRowDto;
            const t = r.applyTime ?? r.approvalTime;
            return t ? formatDateTime(t as string) : '';
          })()
        }}
      </template>
      <template #rowActions="{ row }">
        <ElButton
          link
          type="primary"
          @click.stop="applyLinkableInbound(row as LinkableGoodsReceiptListRowDto)"
        >
          选择
        </ElButton>
      </template>
    </InvDocLinkPickerDialog>
  </div>
  <InvDocTraceScanBridge
    ref="traceScanBridgeRef"
    scene="inventoryOut"
    :default-location-id="sourceLocationId"
  />
</template>

<style scoped lang="scss">
.compact-head-form :deep(.el-form-item) {
  margin-bottom: 0;
}

.compact-head-form :deep(.el-form-item__label) {
  padding-right: 8px;
}

.return-to-supplier-main-pane__grid-wrap :deep(.vxe-grid) {
  min-height: 200px;
}
</style>
