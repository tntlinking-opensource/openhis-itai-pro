<!--
  货位分配单右侧主区：InvMainShell + InvDocActions + 单头 + 明细表格（变更原因手写）。
-->
<script setup lang="ts">
import type { VxeGridProps, VxeGridPropTypes } from '#/adapter/vxe-table';
import type { ApiOptionItem } from '#/types/api-response';

import { computed, nextTick, reactive, ref, watch, onBeforeUnmount, onDeactivated } from 'vue';

import { Trash2 } from '@zxplat/icons';
import { formatDateTime } from '@zxplat/utils';

import InvDocActions from '@inventory/components/inv-doc-actions.vue';
import InvDocDetailGridShell from '@inventory/components/inv-doc-detail-grid-shell.vue';
import InvDocGridToolbar from '@inventory/components/inv-doc-grid-toolbar.vue';
import InvMainShell from '@inventory/components/inv-main-shell.vue';
import type { FormInstance } from 'element-plus';

import {
  ElButton,
  ElDatePicker,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
} from 'element-plus';

import { useVbenVxeGrid } from '#/adapter/vxe-table';
import { bindInvDocCompactColumns } from '#/composables/use-inv-doc-compact-columns';
import {
  applyInventoryRowQtyUnitList,
  applyWarehouseNonInboundProductPickUnitsToRow,
  createInventoryQtyUnitColumn,
  handleWarehouseNonInboundUnitBandChanged,
  hydrateInventoryDetailLineQtyForGrid,
  INV_DOC_HEAD_FORM_GRID_CLASS,
  INV_DOC_HEAD_SECTION_CLASS,
} from '#/utils/inventory/inventory-doc-grid-common';
import { useInventoryDocGridEdit } from '#/composables/use-inventory-doc-grid-edit';
import { useInvDocParentSyncSession } from '#/composables/use-inv-doc-parent-sync-session';
import {
  clearInvDocDraftCacheAfterSave,
  INV_DOC_DRAFT_SCENE,
} from '#/utils/inventory/inv-doc-draft-cache';
import {
  agreeLocationAllocationApi as agreeDeptLocationAllocationApi,
  createLocationAllocationApi as createDeptLocationAllocationApi,
  DEP_LOCATION_ALLOCATION_CATEGORY_ENUM,
  getLocationAllocationDetailApi as getDeptLocationAllocationDetailApi,
  rejectLocationAllocationApi as rejectDeptLocationAllocationApi,
  removeLocationAllocationApi as removeDeptLocationAllocationApi,
  submitLocationAllocationApprovalApi as submitDeptLocationAllocationApprovalApi,
  updateLocationAllocationApi as updateDeptLocationAllocationApi,
  withdrawLocationAllocationApprovalApi as withdrawDeptLocationAllocationApprovalApi,
  type LocationAllocationDetailLineDto as DeptLocationAllocationDetailLineDto,
  type LocationAllocationLineDto as DeptLocationAllocationLineDto,
} from '#/api/inventory/department/location-allocation';
import {
  agreeLocationAllocationApi as agreePharmacyLocationAllocationApi,
  createLocationAllocationApi as createPharmacyLocationAllocationApi,
  getLocationAllocationDetailApi as getPharmacyLocationAllocationDetailApi,
  PHA_LOCATION_ALLOCATION_CATEGORY_ENUM,
  rejectLocationAllocationApi as rejectPharmacyLocationAllocationApi,
  removeLocationAllocationApi as removePharmacyLocationAllocationApi,
  submitLocationAllocationApprovalApi as submitPharmacyLocationAllocationApprovalApi,
  updateLocationAllocationApi as updatePharmacyLocationAllocationApi,
  withdrawLocationAllocationApprovalApi as withdrawPharmacyLocationAllocationApprovalApi,
  type LocationAllocationDetailLineDto as PharmacyLocationAllocationDetailLineDto,
  type LocationAllocationLineDto as PharmacyLocationAllocationLineDto,
} from '#/api/inventory/pharmacy/location-allocation';
import {
  agreeLocationAllocationApi,
  createLocationAllocationApi,
  getLocationAllocationDetailApi,
  rejectLocationAllocationApi,
  removeLocationAllocationApi,
  submitLocationAllocationApprovalApi,
  updateLocationAllocationApi,
  WHS_LOCATION_ALLOCATION_CATEGORY_ENUM,
  withdrawLocationAllocationApprovalApi,
  type LocationAllocationDetailLineDto,
  type LocationAllocationLineDto,
} from '#/api/inventory/warehouse/location-allocation';
import SectionTitle from '#/components/layouts/section-title.vue';
import {
  inventoryPickAvailableQtyAsStockDisplay,
  inventoryPickMedicineCell,
  inventoryPickNumberField,
  inventoryPickStringField,
} from '#/utils/inventory/inventory-product-pick-list';
import {
  applyWarehouseNonInboundBandKindToRow,
  canConvertDisplayQtyToSplitForBands,
  warehouseNonInboundResolveDisplayUnitPrice,
  convertInboundQtyBetweenBandKinds,
  persistDisplayQtyAsSplitForBands,
  resolveInboundLinePersistUnitCodeForBands,
} from '#/utils/inventory/inbound-product-unit-bands';
import {
  buildStocktakeDocActionFlags,
  normalizeStocktakeStatusSort,
  stocktakeStatusLabel,
} from '#/utils/inventory/stocktake-doc-actions';
import {
  isStockOutDocumentEditableStatus,
  isStockOutDocumentRemovableStatus,
} from '#/utils/inventory/stock-out-doc-actions';
import {
  buildInventoryLocationHeadFormRules,
  clearInventoryHeadFormValidation,
  validateInventoryHeadFormFields,
} from '#/utils/inventory/inventory-doc-head-form-validation';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  applyProductPickToInvDocLineLocationStores,
  buildInvDocLineLocationStoreColumns,
  mapDetailLineLocationStoresToRow,
  normalizeInvDocLineStoreId,
  packInvDocLineLocationStoresForApi,
  reloadInvDocGridColumns,
  resolveInvDocProbeWarehouseId,
  useInvDocLineWarehouseStoreOptions,
} from '#/utils/inventory/inv-doc-line-location-store';
import {
  buildInventoryDocPractitionerSelectOptions,
  coercePractitionerIdForSelect,
  INV_ITEM_TABLE_TYPE_DEVICE,
  INV_ITEM_TABLE_TYPE_MEDICATION,
  isSpecificInventoryLocationId,
  normalizeInventoryItemTableTypeOptions,
  resolveDefaultInventoryItemTableType,
  resolveDefaultPractitionerIdForSelect,
  resolveInvDocApprovedByName,
  resolveInvDocPreparedByName,
  resolveInvDocPrintApplyTimeText,
  warnInventoryLocationRequiredByLabel,
} from '#/utils/inventory/inventory-workbench-list';
import { buildInvDocumentTitle, printInvDocument } from '#/utils/print/print-inv-document';
import { resolvePrintHospitalName } from '#/utils/print/resolve-print-hospital-name';
import { useUserStore } from '@zxplat/stores';

defineOptions({ name: 'InventoryLocationAllocationMainPane' });

type LocationAllocationVariant = 'department' | 'pharmacy' | 'warehouse';

interface MedicinePickCell {
  id?: number | string;
  name?: string;
}

interface LocationAllocationPreviewRow {
  id: string;
  medicinePick?: MedicinePickCell | Record<string, unknown>;
  itemTable?: string;
  itemId?: number | string;
  inventoryItemId?: number | string;
  productName: string;
  spec: string;
  manufacturer: string;
  allocateQuantity?: number;
  unitCode: string;
  unitCodeDictText?: string;
  selectedBandKind?: string;
  __prevBandKind?: string;
  unitList?: { label?: string; value: string; value_dictText?: string }[];
  unitBands?: import('#/utils/inventory/inbound-product-unit-bands').InboundProductUnitBand[];
  lotNumber: string;
  reason?: string;
  remake?: string;
  categoryCode?: string;
  price?: number;
  /** 源货位可用量（SPLIT），用于校验分配数量上限 */
  sourceAvailableSplit?: number;
  /** 详情回显账面量（SPLIT） */
  bookQuantitySplit?: number;
  sourceLocationStoreId?: number | string;
  sourceLocationStoreName?: string;
  purposeLocationStoreId?: number | string;
  purposeLocationStoreName?: string;
}

interface Props {
  /** 侧栏当前单据行（制单人/审批人与队列卡片同口径） */
  queueCardRow?: null | Record<string, unknown>;
  variant: LocationAllocationVariant;
  busNo?: string;
  isDraftOrder?: boolean;
  /** 侧栏草稿稳定 id（_clientDraftId），用于 session 缓存隔离 */
  clientDraftId?: string;
  resetKey?: number;
  locationOptions: ApiOptionItem[];
  practitionerOptions?: ApiOptionItem[];
  itemTableTypeOptions?: ApiOptionItem[];
  locationFieldLabel?: string;
  headSectionTitle?: string;
}

const props = withDefaults(defineProps<Props>(), {
  queueCardRow: null,
  busNo: '',
  isDraftOrder: false,
  clientDraftId: '',
  resetKey: 0,
  locationOptions: () => [],
  practitionerOptions: () => [],
  itemTableTypeOptions: () => [],
  locationFieldLabel: '药库',
  headSectionTitle: '货位分配单信息',
});

const emit = defineEmits<{
  documentRemoved: [];
  documentSaved: [{ busNo?: string }];
}>();

const userStore = useUserStore();

const categoryEnum = computed(() => {
  if (props.variant === 'pharmacy') return PHA_LOCATION_ALLOCATION_CATEGORY_ENUM;
  if (props.variant === 'department') return DEP_LOCATION_ALLOCATION_CATEGORY_ENUM;
  return WHS_LOCATION_ALLOCATION_CATEGORY_ENUM;
});

const listSource = computed(() => {
  if (props.variant === 'pharmacy') return 'pharmacy-location-allocation';
  if (props.variant === 'department') return 'dept-location-allocation';
  return 'warehouse-location-allocation';
});

/**
 * 选品门禁：只认单头已选库房，禁止回落到 init 首库。
 * 否则会出现「能选品但货位列仍藏」——头未选时探测不到 ACTIVE 货位。
 */
const productPickGateLocationId = computed(() => {
  if (!isSpecificInventoryLocationId(purposeLocationId.value)) {
    return undefined;
  }
  return (
    preserveApiIdForRequest(purposeLocationId.value) ??
    String(purposeLocationId.value).trim()
  );
});

const normalizedItemTableTypeOptions = computed(() =>
  normalizeInventoryItemTableTypeOptions(props.itemTableTypeOptions),
);

const pinnedPractitionerOptions = ref<ApiOptionItem[]>([]);

const effectivePractitionerOptions = computed(() =>
  buildInventoryDocPractitionerSelectOptions(props.practitionerOptions, {
    pinned: pinnedPractitionerOptions.value,
    userInfo: userStore.userInfo as null | Record<string, unknown>,
  }),
);

function preferredItemTableType(): string {
  return props.variant === 'department'
    ? INV_ITEM_TABLE_TYPE_DEVICE
    : INV_ITEM_TABLE_TYPE_MEDICATION;
}

function firstItemTableTypeValue(): string {
  return resolveDefaultInventoryItemTableType(
    normalizedItemTableTypeOptions.value,
    preferredItemTableType(),
  );
}

function pinPractitionerOption(id: unknown, label?: string) {
  const v = String(id ?? '').trim();
  if (v === '') return;
  const lbl = String(label ?? '').trim();
  if (effectivePractitionerOptions.value.some((o) => o.value === v)) return;
  if (lbl !== '' && lbl !== v) {
    pinnedPractitionerOptions.value = [{ label: lbl, value: v }];
  }
}

function isPresentItemId(v: unknown): boolean {
  if (v === undefined || v === null) return false;
  return String(v).trim() !== '';
}

const headerBusNo = ref<string | undefined>(undefined);
const detailStatusEnum = ref<number | undefined>(undefined);
const purposeLocationId = ref<number | string | undefined>(undefined);
const {
  sourceStoreOptions,
  sourceStoreColumnVisible,
  storeColumnsLayoutRevision,
  purposeStoreOptions,
  purposeStoreColumnVisible,
  noteDetailLinesHaveStores,
  reloadStoreOptionsForWarehouse,
} = useInvDocLineWarehouseStoreOptions({
    sourceWarehouseId: purposeLocationId,
    purposeWarehouseId: purposeLocationId,
  });

/** 按 hasActive + 行上是否有货位事实重装明细货位列。 */
function reloadLocationAllocationStoreColumns(): void {
  const next = buildLocationAllocationColumns();
  gridOptions.columns = next;
  reloadInvDocGridColumns(gridApi, next);
}
const headFormRef = ref<FormInstance>();

const headFormModel = computed(() => ({
  purposeLocationId: purposeLocationId.value ?? '',
}));

const headFormRules = computed(() =>
  buildInventoryLocationHeadFormRules({
    purposeLocationId: props.locationFieldLabel,
  }),
);

const practitionerId = ref<number | string | undefined>(undefined);
const headItemTableType = ref(firstItemTableTypeValue());
const headApplyTime = ref(formatDateTime(new Date()));
const saving = ref(false);

const isNewDraft = computed(() => !headerBusNo.value);
/** 新建草稿或待审核/驳回/已撤回可改 */
const documentEditable = computed(
  () => isNewDraft.value || isStockOutDocumentEditableStatus(detailStatusEnum.value),
);

const headerStatusText = computed(() => {
  if (isNewDraft.value) return '编辑中';
  return stocktakeStatusLabel(detailStatusEnum.value);
});

const docActionFlags = computed(() => {
  const hasPersistedBusNo = Boolean(headerBusNo.value);
  const base = buildStocktakeDocActionFlags({
    hasPersistedBusNo,
    isDraft: isNewDraft.value,
    status: detailStatusEnum.value,
  });
  const busy = saving.value;
  return {
    ...base,
    saveDisabled: base.saveDisabled || busy || !documentEditable.value,
    saveAndSubmitDisabled: base.saveAndSubmitDisabled || busy || !documentEditable.value,
    printDisabled: busy || !hasPersistedBusNo,
  };
});

function resolveOccurrenceTimeForApi(): string {
  const t = String(headApplyTime.value ?? '').trim();
  if (t === '') return formatDateTime(new Date());
  return t.includes('T') ? t.replace('T', ' ') : t;
}

/**
 * 选品回填：项目、库存行、批号、计量带、源/目的货位与分配数量默认值。
 * 分配数量默认=源可用量（展示带），对齐盘点「实盘默认=账面」、出库选品默认可用量，避免选完忘了有多少。
 */
function syncRowFromProductPick(pick: Record<string, unknown>, row: LocationAllocationPreviewRow) {
  row.medicinePick =
    inventoryPickMedicineCell(pick) ?? (pick as LocationAllocationPreviewRow['medicinePick']);
  row.itemTable = inventoryPickStringField(pick, 'productTableName');
  const defId = pick.productDefinitionId;
  row.itemId =
    defId === undefined || defId === null || String(defId).trim() === ''
      ? undefined
      : (defId as number | string);
  const invId = pick.inventoryItemId;
  row.inventoryItemId =
    invId === undefined || invId === null || String(invId).trim() === ''
      ? undefined
      : (invId as number | string);
  row.productName =
    inventoryPickStringField(pick, 'merchandiseName') ||
    inventoryPickStringField(pick, 'productName');
  row.spec = inventoryPickStringField(pick, 'specification');
  row.manufacturer = inventoryPickStringField(pick, 'manufacturer');
  row.lotNumber = inventoryPickStringField(pick, 'lotNumber');
  applyWarehouseNonInboundProductPickUnitsToRow(pick, row, {
    legacyUnitPrice: inventoryPickNumberField(pick, 'purchaseUnitPrice'),
  });
  // 源只读带回；目的不预填，未选则空着
  applyProductPickToInvDocLineLocationStores(pick, row, {
    defaultPurposeFromPick: false,
    clearEmptyPurpose: true,
  });
  // 上限校验用 SPLIT；界面分配数量用展示带可用量（可再改小，不可超过上限）
  const availSplit = inventoryPickNumberField(pick, 'availableQuantity');
  if (Number.isFinite(availSplit)) {
    row.sourceAvailableSplit = availSplit;
    row.bookQuantitySplit = availSplit;
  }
  const availDisplay = inventoryPickAvailableQtyAsStockDisplay(pick);
  // 与盘点实盘=账面、出库默认可用量同口径：有限数量即预填，便于一眼看到源有多少
  if (Number.isFinite(availDisplay)) {
    row.allocateQuantity = availDisplay;
  }
  noteDetailLinesHaveStores(collectGridRows());
  reloadLocationAllocationStoreColumns();
}

/** 切换计量带时同步数量与单价；包装带非整则强制最小单位。 */
function handleLocationAllocationUnitBandChanged(row: LocationAllocationPreviewRow) {
  handleWarehouseNonInboundUnitBandChanged(row, {
    getQty: () => Number(row.allocateQuantity),
    setQty: (qty) => {
      row.allocateQuantity = qty;
    },
    onAfterChanged: () => {
      applyWarehouseNonInboundBandKindToRow(row, String(row.selectedBandKind ?? ''), row.price);
    },
  });
}

/** 新建明细空行（客户端 id，待选品回填）。 */
function createEmptyRow(): LocationAllocationPreviewRow {
  return {
    id: `new-${Date.now()}-${Math.random().toString(36).slice(2, 9)}`,
    medicinePick: undefined,
    itemTable: undefined,
    itemId: undefined,
    productName: '',
    spec: '',
    manufacturer: '',
    allocateQuantity: undefined,
    unitCode: '',
    selectedBandKind: 'LEGACY',
    __prevBandKind: 'LEGACY',
    unitList: [{ value: 'LEGACY', label: '单位' }],
    lotNumber: '',
    reason: '',
    price: undefined,
  };
}

/** 详情行 DTO 转网格行：数量按计量带回显，货位来自详情。 */
function mapDetailLineToGrid(
  ln: DeptLocationAllocationDetailLineDto | LocationAllocationDetailLineDto | PharmacyLocationAllocationDetailLineDto,
  rowIdx: number,
): LocationAllocationPreviewRow {
  const itemIdRaw = ln.itemId;
  const idStr =
    ln.lineId !== undefined && ln.lineId !== null
      ? `ln-${String(ln.lineId)}`
      : itemIdRaw !== undefined && itemIdRaw !== null
        ? `ln-item-${String(itemIdRaw)}-${rowIdx}`
        : `ln-x-${rowIdx}`;
  const name = String(ln.productName ?? '').trim();
  const unitCodeStr = String(ln.unitCode ?? '');
  const rawQty = ln.allocateQuantity === undefined ? undefined : Number(ln.allocateQuantity);
  const catalog = (ln as { productCatalog?: { unitBands?: unknown } }).productCatalog;
  const unitCodeDictText = String(
    ('unitCodeDictText' in ln ? ln.unitCodeDictText : undefined) ?? ln.unitCode ?? '',
  );
  const row: LocationAllocationPreviewRow = {
    id: idStr,
    medicinePick: name ? { id: itemIdRaw as number | string | undefined, name } : undefined,
    itemTable: ln.itemTable,
    itemId: itemIdRaw,
    inventoryItemId:
      'inventoryItemId' in ln && ln.inventoryItemId !== undefined && ln.inventoryItemId !== null
        ? ln.inventoryItemId
        : undefined,
    productName: name,
    spec: String(ln.specification ?? ''),
    manufacturer: String(ln.manufacturer ?? ''),
    allocateQuantity: rawQty,
    unitCode: unitCodeStr,
    unitCodeDictText,
    lotNumber: String(ln.lotNumber ?? ''),
    reason: String(ln.reason ?? ''),
    remake: String(ln.remake ?? ''),
    price: ln.price === undefined ? undefined : Number(ln.price),
  };

  const bookQty = Number(ln.bookQuantity);
  if (Number.isFinite(bookQty)) {
    row.bookQuantitySplit = bookQty;
    row.sourceAvailableSplit = bookQty;
  }

  const absPersisted = rawQty === undefined || !Number.isFinite(rawQty) ? 0 : Math.abs(rawQty);
  const hydrated = hydrateInventoryDetailLineQtyForGrid(
    {
      itemQuantity: absPersisted,
      unitCode: unitCodeStr,
      unitCodeDictText,
      productCatalog: catalog,
    },
    { useSupplyLineHydrate: true },
  );
  row.allocateQuantity = hydrated.displayQty;
  row.unitCode = hydrated.unitCode;
  if (hydrated.unitCodeDictText) {
    row.unitCodeDictText = hydrated.unitCodeDictText;
  }
  if (hydrated.unitBands?.length) {
    row.unitBands = hydrated.unitBands;
    row.unitList = hydrated.unitList;
    row.selectedBandKind = hydrated.bandKind;
    row.__prevBandKind = hydrated.bandKind;
  } else {
    applyInventoryRowQtyUnitList(row);
  }
  if (hydrated.categoryCode) {
    row.categoryCode = hydrated.categoryCode;
  }
  mapDetailLineLocationStoresToRow(
    ln as Record<string, unknown>,
    row,
    purposeStoreOptions.value,
    sourceStoreOptions.value,
  );
  return row;
}

function isLocationAllocationRowComplete(row: LocationAllocationPreviewRow): boolean {
  if (!String(row.itemTable ?? '').trim() || !isPresentItemId(row.itemId)) return false;
  const qty = Number(row.allocateQuantity);
  if (!Number.isFinite(qty) || qty <= 0) return false;
  if (!String(row.unitCode ?? '').trim()) return false;
  if (!String(row.lotNumber ?? '').trim()) return false;
  return true;
}

let LocationAllocationGridEdit!: ReturnType<typeof useInventoryDocGridEdit<LocationAllocationPreviewRow>>;

/** 项目名称列选品完成后进入行编辑态。 */
function handleLocationAllocationProductPick(row: LocationAllocationPreviewRow) {
  void nextTick(async () => {
    await nextTick();
    await LocationAllocationGridEdit.onProductSelected(row);
  });
}

function buildLocationAllocationColumns(): VxeGridPropTypes.Column[] {
  return [
  { type: 'checkbox', width: 48, fixed: 'left', align: 'center' },
  { type: 'seq', title: '序号', width: 52, fixed: 'left', align: 'center' },
  {
    field: 'medicinePick',
    title: '项目名称',
    minWidth: 200,
    fixed: 'left',
    editRender: {
      name: 'PurchaseOrderMedicineSelect',
      props: {
        listSource: listSource,
        query: async () => ({
          productTableName: headItemTableType.value,
          purposeLocationId: productPickGateLocationId.value,
        }),
        onSelected: (product: Record<string, unknown>, row: LocationAllocationPreviewRow) => {
          syncRowFromProductPick(product, row);
          handleLocationAllocationProductPick(row);
        },
      },
    },
    showOverflow: true,
  },
  { field: 'spec', title: '规格', width: 110, showOverflow: true },
  { field: 'manufacturer', title: '厂家', minWidth: 100, showOverflow: true },
  createInventoryQtyUnitColumn({
    qtyField: 'allocateQuantity',
    title: '分配数量',
    allowNegative: false,
    onUnitChange: (row) => handleLocationAllocationUnitBandChanged(row as LocationAllocationPreviewRow),
  }),
  {
    field: 'lotNumber',
    title: '批号',
    width: 120,
    showOverflow: true,
  },
  ...buildInvDocLineLocationStoreColumns({
    sourceStoreOptions,
    purposeStoreOptions,
    sourceVisible: sourceStoreColumnVisible,
    purposeVisible: purposeStoreColumnVisible,
    // 可编：目的下拉；只读（同意后）：双列名称，禁止露主键 id
    mode: documentEditable.value ? 'both' : 'readonly-both',
  }),
  {
    field: 'reason',
    title: '原因',
    minWidth: 140,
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

const gridOptions: VxeGridProps<LocationAllocationPreviewRow> = reactive({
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
    beforeEditMethod: () => documentEditable.value,
  },
  columns: buildLocationAllocationColumns(),
  pagerConfig: { enabled: false },
});

// hasActive / 可编态变化时重载列（同意后切只读货位名列，避免下拉露 id）
watch(
  [storeColumnsLayoutRevision, documentEditable],
  () => {
    const next = buildLocationAllocationColumns();
    gridOptions.columns = next;
    reloadInvDocGridColumns(gridApi, next);
  },
  { flush: 'post' },
);

const LOCATION_ALLOCATION_EDITABLE_COLUMN_FIELDS = new Set([
  '_qtyUnit',
  'medicinePick',
  'reason',
  'purposeLocationStoreId',
]);

const LOCATION_ALLOCATION_EDIT_FIELD_ORDER = [
  'medicinePick',
  '_qtyUnit',
  'purposeLocationStoreId',
  'reason',
] as const;

type LocationAllocationEditField = (typeof LOCATION_ALLOCATION_EDIT_FIELD_ORDER)[number];

const LOCATION_ALLOCATION_VERTICAL_NAV_FIELDS = new Set<LocationAllocationEditField>([
  '_qtyUnit',
  'purposeLocationStoreId',
  'reason',
]);

const LocationAllocationGridKeyboardRef = ref<HTMLElement | null>(null);

/** 明细表键盘区壳绑定（与进货单 InvDocDetailGridShell 同构） */
function bindLocationAllocationGridWrap(el: HTMLElement | null) {
  LocationAllocationGridKeyboardRef.value = el;
}

const [Grid, gridApi] = useVbenVxeGrid<LocationAllocationPreviewRow>({
  gridOptions,
  gridEvents: {
    cellClick: (params: { column?: { field?: string; type?: string }; row: LocationAllocationPreviewRow }) =>
      LocationAllocationGridEdit.onCellClick(params),
    editClosed(params: { row: LocationAllocationPreviewRow }) {
      // 清空目的货位下拉：去掉残留柜名，单元格空着
      if (!normalizeInvDocLineStoreId(params.row.purposeLocationStoreId)) {
        params.row.purposeLocationStoreId = undefined;
        params.row.purposeLocationStoreName = '';
      }
      LocationAllocationGridEdit.syncRowFormMode(params.row);
    },
  },
  class: 'min-h-0 flex-1 !rounded-none !bg-transparent shadow-none',
  gridClass: '!p-0',
});
bindInvDocCompactColumns({
  getBaseColumns: () => buildLocationAllocationColumns(),
  gridOptions,
  getGrid: () =>
    gridApi?.grid as { loadColumn?: (cols: VxeGridPropTypes.Column[]) => void } | null | undefined,
});

LocationAllocationGridEdit = useInventoryDocGridEdit<LocationAllocationPreviewRow>({
  getGridApi: () => gridApi ?? null,
  gridWrapRef: LocationAllocationGridKeyboardRef,
  documentEditable: () => documentEditable.value,
  collectRows: collectGridRows,
  config: {
    rowKey: (row) => row.id,
    productField: 'medicinePick',
    editFieldOrder: LOCATION_ALLOCATION_EDIT_FIELD_ORDER,
    editableFields: LOCATION_ALLOCATION_EDITABLE_COLUMN_FIELDS,
    verticalNavFields: LOCATION_ALLOCATION_VERTICAL_NAV_FIELDS,
    firstFillFieldAfterPick: '_qtyUnit',
    hasProduct: (row) => isPresentItemId(row.itemId),
    isRowComplete: isLocationAllocationRowComplete,
  },
});

function patchLocationAllocationGridEditConfig() {
  const patched = LocationAllocationGridEdit.patchGridOptions({
    ...(gridOptions as Record<string, unknown>),
    editConfig: {
      ...(gridOptions.editConfig as Record<string, unknown>),
      enabled: documentEditable.value,
      showIcon: documentEditable.value,
    },
  });
  Object.assign(gridOptions, patched);
}

watch(
  () => documentEditable.value,
  (editable) => {
    patchLocationAllocationGridEditConfig();
    void nextTick(() => {
      if (!editable) {
        LocationAllocationGridEdit.resetFormMode();
        LocationAllocationGridEdit.clearGridEdit();
      }
    });
  },
  { immediate: true },
);

/** 读取网格全部明细行（含未激活编辑态）。 */
function collectGridRows(): LocationAllocationPreviewRow[] {
  const g = gridApi?.grid as null | { getFullData?: () => LocationAllocationPreviewRow[] };
  return g?.getFullData?.() ?? [];
}

/** 将界面分配数量换算为 SPLIT 以便与源可用量比较 */
function resolveRowAllocateSplitQty(row: LocationAllocationPreviewRow): number | undefined {
  const qty = Number(row.allocateQuantity);
  if (!Number.isFinite(qty) || qty <= 0) return undefined;
  const persisted = persistDisplayQtyAsSplitForBands({
    bands: row.unitBands ?? [],
    displayQty: qty,
    legacyUnitCode: row.unitCode,
    selectedBandKind: row.selectedBandKind,
  });
  const split = Number(persisted.itemQuantity);
  return Number.isFinite(split) ? split : undefined;
}

/** 新建草稿：清单头与明细，经手人默认当前登录人。 */
function resetDetailForCreate() {
  headerBusNo.value = undefined;
  detailStatusEnum.value = undefined;
  pinnedPractitionerOptions.value = [];
  purposeLocationId.value = undefined;
  noteDetailLinesHaveStores([]);
  headItemTableType.value = firstItemTableTypeValue();
  practitionerId.value = resolveDefaultPractitionerIdForSelect(
    effectivePractitionerOptions.value,
    userStore.userInfo as null | Record<string, unknown>,
  );
  headApplyTime.value = formatDateTime(new Date());
  clearInventoryHeadFormValidation(headFormRef.value);
  LocationAllocationGridEdit.resetFormMode();
  void nextTick(() => {
    reloadLocationAllocationStoreColumns();
    gridApi?.grid?.loadData([]);
    patchLocationAllocationGridEditConfig();
  });
}

/** 按单号拉详情并灌入单头、明细网格。 */
async function loadDetail(busNo: string, loadGen?: number) {
  LocationAllocationGridEdit.resetFormMode();
  LocationAllocationGridEdit.clearGridEdit();
  try {
    const res =
      props.variant === 'pharmacy'
        ? await getPharmacyLocationAllocationDetailApi({ busNo })
        : props.variant === 'department'
          ? await getDeptLocationAllocationDetailApi({ busNo })
          : await getLocationAllocationDetailApi({ busNo });
    if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
    const data = res.data;
    if (!data?.busNo) {
      ElMessage.warning('未获取到货位分配单详情');
      return;
    }
    headerBusNo.value = data.busNo;
    detailStatusEnum.value = normalizeStocktakeStatusSort(data.statusEnum);
    // 统一成字符串，避免详情 number / 下拉 string 抖动触发货位列重探测闪藏
    purposeLocationId.value = preserveApiIdForRequest(data.purposeLocationId) ?? undefined;
    // 货位分配同库双列：先等探测完成再组列，避免首进/提审/同意回灌时 hasActive 仍为 false 把列藏死
    await Promise.all([
      reloadStoreOptionsForWarehouse(purposeLocationId.value, 'source'),
      reloadStoreOptionsForWarehouse(purposeLocationId.value, 'purpose'),
    ]);
    if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
    pinnedPractitionerOptions.value = [];
    const detailPractitionerId = data.practitionerId ?? data.applicantId;
    const detailPractitionerLabel =
      'applicantName' in data && data.applicantName ? String(data.applicantName) : undefined;
    pinPractitionerOption(detailPractitionerId, detailPractitionerLabel);
    practitionerId.value = coercePractitionerIdForSelect(
      detailPractitionerId,
      effectivePractitionerOptions.value,
    );
    headApplyTime.value = data.applyTime
      ? String(data.applyTime).includes('T')
        ? String(data.applyTime).replace('T', ' ')
        : String(data.applyTime)
      : formatDateTime(new Date());

    const gridRows = (data.lines ?? []).map((ln, i) => mapDetailLineToGrid(ln, i));
    noteDetailLinesHaveStores(gridRows);
    await nextTick();
    if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
    reloadLocationAllocationStoreColumns();
    gridApi?.grid?.loadData(gridRows);
    patchLocationAllocationGridEditConfig();
  } catch {
    if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
    void nextTick(() => {
      if (loadGen !== undefined && parentSync.isLoadStale(loadGen)) return;
      gridApi?.grid?.loadData([]);
      patchLocationAllocationGridEditConfig();
    });
  }
}

/** 组装保存明细：数量换算为拆零落库，行货位由 packInvDocLineLocationStoresForApi 带出。 */
function buildLinesPayload(
  rows: LocationAllocationPreviewRow[],
): DeptLocationAllocationLineDto[] | LocationAllocationLineDto[] | PharmacyLocationAllocationLineDto[] {
  const occurrenceTime = resolveOccurrenceTimeForApi();
  return rows.map((r) => {
    const qty = Number(r.allocateQuantity);
    const displayQty = Number.isFinite(qty) && qty > 0 ? qty : 0;
    const persisted = persistDisplayQtyAsSplitForBands({
      bands: r.unitBands ?? [],
      displayQty,
      legacyUnitCode: r.unitCode,
      selectedBandKind: r.selectedBandKind,
    });
    const unitCode =
      resolveInboundLinePersistUnitCodeForBands({
        bands: r.unitBands ?? [],
        legacyUnitCode: r.unitCode,
        selectedBandKind: r.selectedBandKind,
      }) || String(r.unitCode ?? '').trim();
    const price = Number(r.price);
    return {
      itemTable: r.itemTable,
      itemId: preserveApiIdForRequest(r.itemId),
      inventoryItemId: preserveApiIdForRequest(r.inventoryItemId),
      allocateQuantity: persisted.itemQuantity,
      unitCode: unitCode || undefined,
      lotNumber: String(r.lotNumber ?? '').trim() || undefined,
      reason: String(r.reason ?? '').trim() || undefined,
      remake: String(r.remake ?? '').trim() || undefined,
      price: Number.isFinite(price) && price > 0 ? price : undefined,
      occurrenceTime,
      ...packInvDocLineLocationStoresForApi(r),
    };
  });
}

/** 保存前校验单头库房/经手人及各行项目、数量、批号与源可用量。 */
function validateBeforeSave(rows: LocationAllocationPreviewRow[]): boolean {
  if (!isSpecificInventoryLocationId(purposeLocationId.value)) {
    warnInventoryLocationRequiredByLabel(props.locationFieldLabel);
    return false;
  }
  const pid = practitionerId.value;
  if (pid === undefined || pid === null || String(pid).trim() === '') {
    ElMessage.warning('请选择经手人');
    return false;
  }
  if (rows.length === 0) {
    ElMessage.warning('请至少添加一行分配明细');
    return false;
  }
  for (const [i, r] of rows.entries()) {
    if (!String(r.itemTable ?? '').trim() || !isPresentItemId(r.itemId)) {
      ElMessage.warning(`第 ${i + 1} 行请选择项目`);
      return false;
    }
    const qty = Number(r.allocateQuantity);
    if (!Number.isFinite(qty) || qty <= 0) {
      ElMessage.warning(`第 ${i + 1} 行分配数量须大于 0`);
      return false;
    }
    if (!String(r.unitCode ?? '').trim()) {
      ElMessage.warning(`第 ${i + 1} 行单位不能为空`);
      return false;
    }
    if (!String(r.lotNumber ?? '').trim()) {
      ElMessage.warning(`第 ${i + 1} 行批号不能为空`);
      return false;
    }
    if (!canConvertDisplayQtyToSplitForBands(r.unitBands ?? [], qty, r.selectedBandKind)) {
      ElMessage.warning(`第 ${i + 1} 行无法将数量换算为拆零单位，请检查计量带`);
      return false;
    }
    const splitQty = resolveRowAllocateSplitQty(r);
    const cap = r.sourceAvailableSplit ?? r.bookQuantitySplit;
    if (splitQty !== undefined && cap !== undefined && Number.isFinite(cap) && splitQty > cap) {
      ElMessage.warning(`第 ${i + 1} 行分配数量不能超过源货位可用量`);
      return false;
    }
  }
  return true;
}

/** 保存：新建走 create，已存在走 update；返回当前单号。 */
async function persistLocationAllocation(): Promise<string | undefined> {
  // 重入护栏：须在首行置 busy，避免双击在 await 前并发两次 create
  if (saving.value) return undefined;
  saving.value = true;
  try {
    if (!documentEditable.value) {
      ElMessage.warning('当前状态不允许修改');
      return undefined;
    }
    const rows = collectGridRows();
    if (!validateBeforeSave(rows)) return undefined;

    const lines = buildLinesPayload(rows);
    const common = {
      purposeLocationId:
        preserveApiIdForRequest(purposeLocationId.value) ??
        (purposeLocationId.value as number | string),
      practitionerId:
        preserveApiIdForRequest(practitionerId.value) ??
        (practitionerId.value as number | string),
      categoryEnum: categoryEnum.value,
      lines,
    };

    const existingBusNo = String(headerBusNo.value ?? '').trim();
    if (existingBusNo) {
      if (props.variant === 'pharmacy') {
        await updatePharmacyLocationAllocationApi({ busNo: existingBusNo, ...common });
      } else if (props.variant === 'department') {
        await updateDeptLocationAllocationApi({ busNo: existingBusNo, ...common });
      } else {
        await updateLocationAllocationApi({ busNo: existingBusNo, ...common });
      }
      ElMessage.success('保存成功');
      await loadDetail(existingBusNo);
      emit('documentSaved', { busNo: existingBusNo });
      return existingBusNo;
    }

    const res =
      props.variant === 'pharmacy'
        ? await createPharmacyLocationAllocationApi(common)
        : props.variant === 'department'
          ? await createDeptLocationAllocationApi(common)
          : await createLocationAllocationApi(common);

    const no = res.data?.busNo;
    ElMessage.success('新建成功');
    if (no) {
      headerBusNo.value = no;
      detailStatusEnum.value = normalizeStocktakeStatusSort(res.data?.statusEnum) ?? 1;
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
    scene:
      props.variant === 'pharmacy'
        ? INV_DOC_DRAFT_SCENE.pharmacyLocationAllocation
        : props.variant === 'department'
          ? INV_DOC_DRAFT_SCENE.deptLocationAllocation
          : INV_DOC_DRAFT_SCENE.warehouseLocationAllocation,
    clientDraftId: props.clientDraftId,
    busNo,
  });
  parentSync.clearDraftSnap();
}

async function handleSaveDoc() {
  const no = await persistLocationAllocation();
  if (!no) return;
  clearDraftPersistAfterSave(no);
}

async function handleSaveAndSubmitDoc() {
  // 在提交审批阶段继续置灰，避免保存结束后瞬间二次点击再跑一遍 save+submit
  if (saving.value) return;
  const no = await persistLocationAllocation();
  if (!no) return;
  clearDraftPersistAfterSave(no);
  saving.value = true;
  try {
    await handleSubmitApproval();
  } finally {
    saving.value = false;
  }
}

async function handleRemoveDoc() {
  if (isNewDraft.value) {
    try {
      await ElMessageBox.confirm('确认放弃该草稿？', '提示', { type: 'warning' });
    } catch {
      return;
    }
    clearInvDocDraftCacheAfterSave({
      scene:
        props.variant === 'pharmacy'
          ? INV_DOC_DRAFT_SCENE.pharmacyLocationAllocation
          : props.variant === 'department'
            ? INV_DOC_DRAFT_SCENE.deptLocationAllocation
            : INV_DOC_DRAFT_SCENE.warehouseLocationAllocation,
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
    await ElMessageBox.confirm('确认删除整张货位分配单？', '提示', { type: 'warning' });
  } catch {
    return;
  }
  try {
    if (props.variant === 'pharmacy') {
      await removePharmacyLocationAllocationApi({ busNo: no });
    } else if (props.variant === 'department') {
      await removeDeptLocationAllocationApi({ busNo: no });
    } else {
      await removeLocationAllocationApi({ busNo: no });
    }
    clearDraftPersistAfterSave(no);
    ElMessage.success('已删除');
    resetDetailForCreate();
    emit('documentRemoved');
  } catch {
    /* handled */
  }
}

async function handleSubmitApproval() {
  const no = headerBusNo.value;
  if (!no) return;
  try {
    const res =
      props.variant === 'pharmacy'
        ? await submitPharmacyLocationAllocationApprovalApi({ busNo: no })
        : props.variant === 'department'
          ? await submitDeptLocationAllocationApprovalApi({ busNo: no })
          : await submitLocationAllocationApprovalApi({ busNo: no });
    if (res.data?.statusEnum !== undefined && res.data.statusEnum !== null) {
      detailStatusEnum.value = normalizeStocktakeStatusSort(res.data.statusEnum);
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
    const res =
      props.variant === 'pharmacy'
        ? await withdrawPharmacyLocationAllocationApprovalApi({ busNo: no })
        : props.variant === 'department'
          ? await withdrawDeptLocationAllocationApprovalApi({ busNo: no })
          : await withdrawLocationAllocationApprovalApi({ busNo: no });
    if (res.data?.statusEnum !== undefined && res.data.statusEnum !== null) {
      detailStatusEnum.value = normalizeStocktakeStatusSort(res.data.statusEnum);
    }
    ElMessage.success('已撤回');
    await loadDetail(no);
    emit('documentSaved', { busNo: no });
  } catch {
    /* handled */
  }
}

async function handleApprove() {
  const no = headerBusNo.value;
  if (!no) return;
  try {
    const body = { busNo: no };
    if (props.variant === 'pharmacy') {
      await agreePharmacyLocationAllocationApi(body);
    } else if (props.variant === 'department') {
      await agreeDeptLocationAllocationApi(body);
    } else {
      await agreeLocationAllocationApi(body);
    }
    ElMessage.success('审批同意');
    await loadDetail(no);
    emit('documentSaved', { busNo: no });
  } catch {
    /* handled */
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
    // 前后端统一字段名 rejectReason（对齐订货单等库存单据）
    const body = { busNo: no, rejectReason: value };
    if (props.variant === 'pharmacy') {
      await rejectPharmacyLocationAllocationApi(body);
    } else if (props.variant === 'department') {
      await rejectDeptLocationAllocationApi(body);
    } else {
      await rejectLocationAllocationApi(body);
    }
    ElMessage.success('已驳回');
    await loadDetail(no);
    emit('documentSaved', { busNo: no });
  } catch (e) {
    if (e === 'cancel') return;
  }
}

async function addItem() {
  if (!documentEditable.value) return;
  const headFields = ['purposeLocationId'];
  if (!(await validateInventoryHeadFormFields(headFormRef.value, headFields))) {
    return;
  }
  const $grid = gridApi?.grid;
  if (!$grid) return;
  const record = createEmptyRow();
  const { row } = await $grid.insertAt(record, null);
  await $grid.$nextTick();
  if (row) {
    await $grid.scrollToRow(row);
    await LocationAllocationGridEdit.enterRowFormMode(row as LocationAllocationPreviewRow, 'medicinePick');
  }
}

async function deleteItem(row: 'select' | LocationAllocationPreviewRow) {
  if (!documentEditable.value) return;
  const $grid = gridApi?.grid;
  if (!$grid) return;
  const checked = $grid.getCheckboxRecords() as LocationAllocationPreviewRow[];
  if (row === 'select' && checked.length === 0) return;
  await $grid.remove(row === 'select' ? checked : row);
}

interface LocationAllocationDraftSnap {
  purposeLocationId?: number | string;
  practitionerId?: number | string;
  headItemTableType: string;
  headApplyTime: string;
  rows: LocationAllocationPreviewRow[];
}

const parentSync = useInvDocParentSyncSession<LocationAllocationDraftSnap>({
  scene: () =>
    props.variant === 'pharmacy'
      ? INV_DOC_DRAFT_SCENE.pharmacyLocationAllocation
      : props.variant === 'department'
        ? INV_DOC_DRAFT_SCENE.deptLocationAllocation
        : INV_DOC_DRAFT_SCENE.warehouseLocationAllocation,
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
function captureLocationAllocationDraftSnap(): LocationAllocationDraftSnap {
  return {
    purposeLocationId: purposeLocationId.value,
    practitionerId: practitionerId.value,
    headItemTableType: headItemTableType.value,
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
      captureDraft: captureLocationAllocationDraftSnap,
      restoreDraft: async (snap) => {
        headerBusNo.value = undefined;
        detailStatusEnum.value = undefined;
        purposeLocationId.value = snap.purposeLocationId;
        practitionerId.value = snap.practitionerId;
        headItemTableType.value = snap.headItemTableType;
        headApplyTime.value = snap.headApplyTime;
        LocationAllocationGridEdit.resetFormMode();
        // 与 loadDetail 同构：先等货位探测再按行回显组列，禁止草稿恢复丢货位列
        if (isSpecificInventoryLocationId(purposeLocationId.value)) {
          await Promise.all([
            reloadStoreOptionsForWarehouse(purposeLocationId.value, 'source'),
            reloadStoreOptionsForWarehouse(purposeLocationId.value, 'purpose'),
          ]);
        }
        noteDetailLinesHaveStores(snap.rows);
        await nextTick();
        reloadLocationAllocationStoreColumns();
        gridApi?.grid?.loadData(snap.rows);
        patchLocationAllocationGridEditConfig();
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
function flushLocationAllocationDraftPersist(): void {
  parentSync.flushPersist({
    getLocalPersistedBusNo: () => headerBusNo.value,
    captureDraft: captureLocationAllocationDraftSnap,
  });
}

onBeforeUnmount(() => {
  flushLocationAllocationDraftPersist();
});

onDeactivated(() => {
  flushLocationAllocationDraftPersist();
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

// 单头选中库房：先 probe 货位选项再重装列
watch(
  () => resolveInvDocProbeWarehouseId(purposeLocationId.value),
  (id) => {
    if (!id) {
      reloadLocationAllocationStoreColumns();
      return;
    }
    void (async () => {
      await Promise.all([
        reloadStoreOptionsForWarehouse(id, 'source'),
        reloadStoreOptionsForWarehouse(id, 'purpose'),
      ]);
      reloadLocationAllocationStoreColumns();
    })();
  },
);

watch(
  normalizedItemTableTypeOptions,
  (opts) => {
    if (opts.length === 0) return;
    const current = String(headItemTableType.value ?? '').trim();
    if (!current || !opts.some((o) => o.value === current)) {
      headItemTableType.value = resolveDefaultInventoryItemTableType(
        opts,
        preferredItemTableType(),
      );
    }
  },
  { immediate: true },
);

watch(
  effectivePractitionerOptions,
  (opts) => {
    if (opts.length === 0) return;
    const current = String(practitionerId.value ?? '').trim();
    if (!current || !opts.some((o) => o.value === current)) {
      practitionerId.value = resolveDefaultPractitionerIdForSelect(
        opts,
        userStore.userInfo as null | Record<string, unknown>,
      );
    }
  },
  { deep: true },
);

/** 解析下拉选项展示名 */
function resolvePrintOptionLabel(options: ApiOptionItem[] | undefined, value: unknown): string {
  const key = String(value ?? '').trim();
  if (!key) return '';
  const hit = options?.find((item) => String(item.value ?? '') === key);
  return String(hit?.label ?? '').trim();
}

/** 解析单头库房展示名 */
function resolvePrintLocationName(value: unknown): string {
  return resolvePrintOptionLabel(props.locationOptions, value);
}

/** 打印明细单价（按当前计量带展示） */
function resolveLocationAllocationPrintUnitPrice(row: LocationAllocationPreviewRow): number | undefined {
  const raw = Number(row.price);
  const kind = String(row.selectedBandKind ?? '').trim();
  const bands = row.unitBands ?? [];
  if (bands.length > 0 && kind && kind.toUpperCase() !== 'LEGACY') {
    return warehouseNonInboundResolveDisplayUnitPrice({
      bands,
      displayBandKind: kind,
      legacyUnitPrice: Number.isFinite(raw) ? raw : undefined,
    });
  }
  return Number.isFinite(raw) ? raw : undefined;
}

/** 明细行当前计量单位展示文案 */
function resolveLocationAllocationPrintUnitLabel(row: LocationAllocationPreviewRow): string {
  const kind = String(row.selectedBandKind ?? '').trim();
  const byKind = row.unitList?.find((item) => String(item.value ?? '') === kind);
  if (byKind) {
    return String(byKind.label ?? byKind.value_dictText ?? '').trim();
  }
  return String(row.unitCodeDictText ?? row.unitCode ?? '').trim();
}

/** 打印或预览货位分配单（复用盘点模版；打印前裁掉账面/实盘列，仅填 diffQty/diffAmount） */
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

  const locationName = resolvePrintLocationName(purposeLocationId.value);
  const itemTypeText = resolvePrintOptionLabel(
    normalizedItemTableTypeOptions.value,
    headItemTableType.value,
  );
  const documentTitle = buildInvDocumentTitle(locationName, '货位分配单');
  // 打印制单时间取侧栏单据实际审批时间，禁止用单头缺省「当前时刻」冒充
  const applyTimeText = resolveInvDocPrintApplyTimeText({
    queueCardRow: props.queueCardRow as null | Record<string, unknown>,
  });

  const lineRows = productRows.map((row) => ({
    productName: String(row.productName ?? '').trim(),
    specText: String(row.spec ?? '').trim(),
    manufacturerText: String(row.manufacturer ?? '').trim(),
    lotNumber: String(row.lotNumber ?? '').trim(),
    diffQty: row.allocateQuantity,
    unitLabel: resolveLocationAllocationPrintUnitLabel(row),
    unitPrice: resolveLocationAllocationPrintUnitPrice(row),
    reasonText: String(row.reason ?? '').trim(),
  }));

  const preparedByName = resolveInvDocPreparedByName(
    props.queueCardRow as null | Record<string, unknown>,
  );
  const approvedByName = resolveInvDocApprovedByName(
    props.queueCardRow as null | Record<string, unknown>,
  );
  await printInvDocument({
    family: 'stocktake',
    source: {
      hospitalName: resolvePrintHospitalName(),
      documentTitle,
      docNo: busNo,
      applyTimeText,
      itemTypeText,
      sourceLocationText: locationName,
      destLocationText: '',
      lineRows,
      preparedByName,
      approvedByName,
    },
    bizRef: { busNo, docKind: 'location-allocation', variant: props.variant },
    jobName: documentTitle,
    preview: payload?.preview === true,
  });
}
</script>

<template>
  <div class="location-allocation-main-pane flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden">
    <InvMainShell>
      <template #actionBar>
        <div class="flex w-full flex-wrap items-center justify-end gap-2">
          <InvDocActions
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
        class="flex min-h-0 flex-1 flex-col gap-2 overflow-hidden px-2 pt-2"
        @mousedown="LocationAllocationGridEdit.onSurfaceMouseDown"
      >
        <div :class="INV_DOC_HEAD_SECTION_CLASS">
          <div class="inv-doc-head-meta">
            <SectionTitle :title="headSectionTitle" class="min-w-0" />
            <div class="inv-doc-head-meta__right">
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
            class="compact-head-form location-allocation-head-form mt-1"
          >
            <div :class="INV_DOC_HEAD_FORM_GRID_CLASS">
              <ElFormItem label="单据号">
                <ElInput :model-value="headerBusNo ?? ''" disabled placeholder="保存后生成" />
              </ElFormItem>
              <ElFormItem :label="locationFieldLabel" prop="purposeLocationId">
                <ElSelect
                  v-model="purposeLocationId"
                  class="w-full"
                  filterable
                  clearable
                  placeholder="请选择"
                  :disabled="!documentEditable"
                >
                  <ElOption
                    v-for="loc in locationOptions"
                    :key="String(loc.value)"
                    :label="loc.label"
                    :value="loc.value"
                  />
                </ElSelect>
              </ElFormItem>
              <ElFormItem label="经手人">
                <ElSelect
                  v-model="practitionerId"
                  class="w-full"
                  filterable
                  clearable
                  placeholder="请选择经手人"
                  :disabled="!documentEditable"
                >
                  <ElOption
                    v-for="p in effectivePractitionerOptions"
                    :key="String(p.value)"
                    :label="p.label"
                    :value="p.value"
                  />
                </ElSelect>
              </ElFormItem>
              <ElFormItem label="项目类型">
                <ElSelect
                  v-model="headItemTableType"
                  class="w-full"
                  filterable
                  placeholder="请选择"
                  :disabled="!documentEditable"
                >
                  <ElOption
                    v-for="t in normalizedItemTableTypeOptions"
                    :key="String(t.value)"
                    :label="t.label"
                    :value="String(t.value)"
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
            </div>
          </ElForm>
        </div>

        <InvDocDetailGridShell
          :bind-grid-wrap="bindLocationAllocationGridWrap"
          :on-grid-keydown="LocationAllocationGridEdit.onGridKeydown"
        >
          <Grid class="min-h-0 flex-1">
            <template #toolbar-actions>
              <InvDocGridToolbar
                v-if="documentEditable"
                @add="addItem"
                @delete-selected="deleteItem('select')"
              />
            </template>
            <template #action="{ row }">
              <ElButton
                v-if="documentEditable"
                type="danger"
                text
                @click="deleteItem(row as LocationAllocationPreviewRow)"
              >
                <Trash2 class="size-4" />
                删除
              </ElButton>
            </template>
          </Grid>
        </InvDocDetailGridShell>
      </div>
    </InvMainShell>
  </div>
</template>

<style scoped lang="scss">
.compact-head-form :deep(.el-form-item) {
  margin-bottom: 0;
}

.compact-head-form :deep(.el-form-item__label) {
  padding-right: 8px;
}

.inv-doc-head-section {
  border-bottom: 1px solid var(--el-border-color-lighter);
}
</style>
