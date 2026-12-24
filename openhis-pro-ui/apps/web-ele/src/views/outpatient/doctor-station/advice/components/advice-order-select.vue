<script setup lang="ts">
import type { VxeGridInstance } from 'vxe-table';

import type { AdviceProductOption, ProductQueryParams } from '../services/advice.types';

import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';

import { Search } from '@element-plus/icons-vue';
import { useDebounceFn } from '@vueuse/core';
import { ElButton, ElIcon, ElMessage, ElPagination, ElSwitch } from 'element-plus';
import { VxeInput, VxePulldown } from 'vxe-pc-ui';
import { VxeGrid } from 'vxe-table';

import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

import {
  formatAdviceCatalogStockCellText,
  isAdviceCatalogZeroStock,
} from '../services/advice-list';

interface ProductColumn {
  prop: string;
  label: string;
  width?: number;
}

type AdviceCategory = 'ALL' | 'DEVICE' | 'MEDICATION' | 'SERVICE';

defineOptions({ name: 'AdviceOrderSelect' });

const props = withDefaults(
  defineProps<{
    columns: ProductColumn[];
    /** 收起态展示：选药后下拉未再打开时内部 options 可能为空，用于稳定回显项目名称。 */
    displayLabel?: string;
    /**
     * 父级递增时自动展开下拉表格（如「新增医嘱」打开空白编辑卡）；未传或 ≤0 时不处理。
     * 收起态行请传 0，避免误展开。
     */
    expandNonce?: number;
    /**
     * 父级递增时强制打开下拉（头栏切换目录等）；已开则只重拉，不关。
     */
    reopenNonce?: number;
    /**
     * 父级递增时仅聚焦检索框、不展开下拉（如保存成功后继续录药）；收起态行请传 0。
     */
    focusTriggerNonce?: number;
    /**
     * 已选项目时，首次展开是否回填当前药名（编辑态换药不闪空）。
     * 用户一旦改过检索，再展开不再强制回填旧名，直到换选新品；默认 false。
     */
    keepSelectedLabelOnOpen?: boolean;
    modelValue: string;
    placeholder?: string;
    remoteMethod: (params: ProductQueryParams) => Promise<{
      content: AdviceProductOption[];
      totalElements: number;
    }>;
    /**
     * 下拉面板左侧最少留白（px，相对中药处方面板左缘）。
     * 用于露出下方药名/剂量列；0 表示不调整。
     */
    dropdownLeftClearance?: number;
    /**
     * 中药处方：下拉左缘贴剂量列右侧，右缘贴处方面板行尾。
     */
    dropdownFillToHostRight?: boolean;
    /**
     * 中药处方：下拉左缘与检索输入框（表单）左缘对齐。
     */
    dropdownAlignTriggerLeft?: boolean;
    /**
     * true：选品结果嵌在开立卡行内展开（不浮层）；
     * false：Vxe 下拉（中药等贴边定位）。
     */
    useDialog?: boolean;
    /**
     * 外部控制目录分类（开立卡头栏 Tab）；
     * 未传时组件内自管（中药浮层仍展示 Tab）。
     */
    category?: AdviceCategory;
    /** 嵌入态是否自绘分类 Tab；开立卡头栏托管时传 false */
    showCategoryTabs?: boolean;
  }>(),
  {
    displayLabel: '',
    expandNonce: 0,
    reopenNonce: 0,
    focusTriggerNonce: 0,
    keepSelectedLabelOnOpen: false,
    dropdownLeftClearance: 0,
    dropdownFillToHostRight: false,
    dropdownAlignTriggerLeft: false,
    useDialog: false,
    category: undefined,
    showCategoryTabs: true,
  },
);

const emit = defineEmits<{
  select: [row: AdviceProductOption];
  'update:modelValue': [value: string];
  'update:category': [value: AdviceCategory];
}>();

const ADVICE_CATEGORY_TABS: Array<{ code: AdviceCategory; label: string }> = [
  { code: 'ALL', label: '全部' },
  { code: 'MEDICATION', label: '药品' },
  { code: 'SERVICE', label: '诊疗' },
  { code: 'DEVICE', label: '耗材' },
];

const internalCategory = ref<AdviceCategory>(props.category ?? 'ALL');

const activeCategory = computed({
  get: () => props.category ?? internalCategory.value,
  set: (value: AdviceCategory) => {
    internalCategory.value = value;
    emit('update:category', value);
  },
});

watch(
  () => props.category,
  (value) => {
    if (value == null) return;
    if (internalCategory.value === value) return;
    internalCategory.value = value;
  },
);
const showPopup = ref(false);
/** 嵌入态点击外侧判定用宿主根节点 */
const rootHostRef = ref<HTMLElement | null>(null);
const keyword = ref('');
/** 只看库存>0；默认开=后端分页过滤，关则含零库存 */
const onlyPositiveStock = ref(true);
const loading = ref(false);
const options = ref<AdviceProductOption[]>([]);
const pageNo = ref(1);
/** 全站统一：默认 20；选项 10 / 20 / 50（08 §3）；一屏可见行数不改变 pageSize */
const pageSize = ref(20);
const pageSizes = [10, 20, 50] as const;
const total = ref(0);
/**
 * 下拉表体固定约 5 行可视高度（表内滚动翻页内数据）；
 * 分页条在表外。行少时按实际行数收高，避免底下大块空白。
 */
const DROPDOWN_VISIBLE_ROWS = 5;
const DROPDOWN_ROW_HEIGHT = 36;
const DROPDOWN_HEADER_HEIGHT = 36;

/** 表头 + min(本页行数, 5) 行；无数据时仍占 5 行空位 */
function resolveDropdownGridHeight(rowCount: number): number {
  const rows =
    rowCount > 0
      ? Math.min(rowCount, DROPDOWN_VISIBLE_ROWS)
      : DROPDOWN_VISIBLE_ROWS;
  return DROPDOWN_HEADER_HEIGHT + rows * DROPDOWN_ROW_HEIGHT;
}

const pageCountText = computed(() => {
  const size = Math.max(1, pageSize.value || 1);
  const pages = Math.max(1, Math.ceil((total.value || 0) / size));
  return `共 ${pages} 页`;
});
/** 远程拉取代数：忽略关闭后/连续打开时的过期响应 */
let loadGeneration = 0;

const gridRef = ref<VxeGridInstance<AdviceProductOption>>();
/** 触发区容器，用于自动展开后聚焦内部 input */
const triggerWrapRef = ref<HTMLElement | null>(null);
/** 弹层内键盘高亮行（与 VxeGrid 当前行同步） */
const keyboardRowIndex = ref(-1);

function productTableNamesForCategory(cat: AdviceCategory): string[] | undefined {
  if (cat === 'ALL') return undefined;
  if (cat === 'MEDICATION') return ['med_medication_definition'];
  if (cat === 'SERVICE') return ['wkf_activity_definition'];
  if (cat === 'DEVICE') return ['adm_device_definition'];
  return undefined;
}

const selectedLabel = computed(() => {
  const id = props.modelValue;
  if (!id) return '';
  const fromParent = props.displayLabel.trim();
  if (fromParent) return fromParent;
  const row = options.value.find((item) => item.id === id);
  return row?.name || '';
});

/**
 * 本轮打开下拉后是否已改过检索词。
 * 未改过时已选药品继续显示名称，避免打开瞬间变空触发 clearable 清掉 selectedId。
 */
const searchEdited = ref(false);
/**
 * 当前 selectedId 下用户已改过检索：再展开不再强制回填旧药名，直到换选新品。
 */
const skipSelectedLabelSeed = ref(false);

/** 选中项变化：允许下一次展开再回填新药名 */
watch(
  () => props.modelValue,
  () => {
    skipSelectedLabelSeed.value = false;
  },
);

/** 中药等「不保留上次选品」场景：清空检索词/分类/旧列表，避免下一味看起来像空列表 */
function resetEphemeralSearchState() {
  keyword.value = '';
  searchEdited.value = false;
  activeCategory.value = 'ALL';
  onlyPositiveStock.value = true;
  pageNo.value = 1;
  options.value = [];
  gridOptions.data = [];
  total.value = 0;
  keyboardRowIndex.value = -1;
}

/** 标记用户正在换药检索，后续展开勿再灌回旧药名 */
function markSearchingToReplaceSelection() {
  searchEdited.value = true;
  if (props.keepSelectedLabelOnOpen) {
    skipSelectedLabelSeed.value = true;
  }
}

/** 打开下拉前准备检索态：西药首次保留药名；已改检索则空白；中药强制空白重搜 */
function prepareOpenKeyword() {
  searchEdited.value = false;
  if (props.keepSelectedLabelOnOpen) {
    // 用户已改过检索（想换药）：空白重搜，勿把旧药名盖回去
    if (skipSelectedLabelSeed.value) {
      keyword.value = '';
      return;
    }
    if (props.modelValue) {
      const label = selectedLabel.value;
      if (label) {
        keyword.value = label;
      }
    }
    return;
  }
  // 中药/连续加药：不沿用上一味关键字与旧 options（否则 exclude 后常表现为空表）
  resetEphemeralSearchState();
}

/**
 * 展开后短时忽略 Enter 选中，避免：
 * - 剂量框短时间双击回车展开后连带第三次回车误选首行
 * - 检索框回车刚展开时连按误选
 */
const ENTER_SELECT_GUARD_MS = 450;
let enterSelectGuardUntil = 0;

/** 开启 Enter 选中防抖窗口 */
function armEnterSelectGuard() {
  enterSelectGuardUntil = Date.now() + ENTER_SELECT_GUARD_MS;
}

/** 当前是否处于 Enter 选中防抖期内 */
function isEnterSelectGuarded() {
  return Date.now() < enterSelectGuardUntil;
}

/** 查找当前实例已 transfer 到 body 的选品下拉面板 */
function findTransferredDropdownPanel(): HTMLElement | null {
  const nodes = document.querySelectorAll<HTMLElement>('.vxe-pulldown--panel');
  for (const node of nodes) {
    if (!node.querySelector('.advice-order-select-dropdown')) continue;
    const style = getComputedStyle(node);
    if (style.display === 'none' || style.visibility === 'hidden') continue;
    return node;
  }
  return null;
}

/** 给元素写入宽高定位（!important，避免被 vxe / Tailwind 盖掉） */
function setImportantStyle(el: HTMLElement, prop: string, value: string) {
  el.style.setProperty(prop, value, 'important');
}

/** 中药选品列表固定宽度（小于原 820，避免超宽后被 vxe 左移再二次校正） */
const TCM_DROPDOWN_WIDTH_PX = 680;

function needsDropdownHostLayout() {
  return (
    Boolean(props.dropdownAlignTriggerLeft) ||
    Boolean(props.dropdownFillToHostRight) ||
    Number(props.dropdownLeftClearance ?? 0) > 0
  );
}

/**
 * 校正下拉定位（成功返回 true）：
 * - alignTriggerLeft：左缘贴检索框，宽度固定 TCM_DROPDOWN_WIDTH_PX
 * - fillToHostRight：左缘相对剂量列右缘，右缘撑满药表行尾
 * - 否则仅按 dropdownLeftClearance 推左缘
 */
function applyDropdownHostLayout(): boolean {
  const alignTriggerLeft = Boolean(props.dropdownAlignTriggerLeft);
  const fillToHostRight = Boolean(props.dropdownFillToHostRight);
  const clearance = Number(props.dropdownLeftClearance ?? 0);
  if (!needsDropdownHostLayout()) return false;

  const panel = findTransferredDropdownPanel();
  if (!panel) return false;
  const trigger = triggerWrapRef.value;
  const host = trigger?.closest('.tcm-rx-panel') ?? trigger?.closest('.tcm-herb-workspace') ?? null;

  // 优先：左缘贴齐检索表单 + 固定较小宽度（首帧完成，避免二次跳动）
  if (alignTriggerLeft && trigger) {
    const leftPx = `${Math.round(trigger.getBoundingClientRect().left)}px`;
    const widthPx = `${TCM_DROPDOWN_WIDTH_PX}px`;
    setImportantStyle(panel, 'left', leftPx);
    setImportantStyle(panel, 'right', 'auto');
    setImportantStyle(panel, 'width', widthPx);
    setImportantStyle(panel, 'max-width', widthPx);
    setImportantStyle(panel, 'min-width', '0');
    setImportantStyle(panel, 'box-sizing', 'border-box');
    const sized = panel.querySelectorAll<HTMLElement>(
      '.advice-order-select-dropdown, .vxe-pulldown--wrapper, .vxe-pulldown--panel-wrapper',
    );
    sized.forEach((el) => {
      setImportantStyle(el, 'width', '100%');
      setImportantStyle(el, 'max-width', 'none');
      setImportantStyle(el, 'min-width', '0');
      setImportantStyle(el, 'box-sizing', 'border-box');
    });
    return true;
  }

  if (fillToHostRight && host) {
    const hostRect = host.getBoundingClientRect();
    const doseEl = host.querySelector('.tcm-herb-workspace__col-dose');
    const stripsEl = host.querySelector('.tcm-herb-workspace__strips');
    // 剂量右缘 -8（相对上一版再右移 20px）；右缘贴药表 strips 行尾
    const left = doseEl
      ? doseEl.getBoundingClientRect().right - 8
      : hostRect.left + (clearance > 0 ? clearance : 220);
    const right = (stripsEl ?? host).getBoundingClientRect().right;
    const width = Math.max(360, Math.round(right - left));
    const leftPx = `${Math.round(left)}px`;
    const widthPx = `${width}px`;
    setImportantStyle(panel, 'left', leftPx);
    setImportantStyle(panel, 'right', 'auto');
    setImportantStyle(panel, 'width', widthPx);
    setImportantStyle(panel, 'max-width', widthPx);
    setImportantStyle(panel, 'min-width', '0');
    setImportantStyle(panel, 'box-sizing', 'border-box');
    const sized = panel.querySelectorAll<HTMLElement>(
      '.advice-order-select-dropdown, .vxe-pulldown--wrapper, .vxe-pulldown--panel-wrapper',
    );
    sized.forEach((el) => {
      setImportantStyle(el, 'width', '100%');
      setImportantStyle(el, 'max-width', 'none');
      setImportantStyle(el, 'min-width', '0');
      setImportantStyle(el, 'box-sizing', 'border-box');
    });
    return true;
  }

  if (!host || !(clearance > 0)) return false;
  const baseLeft = host.getBoundingClientRect().left;
  const minLeft = baseLeft + clearance;
  const currentLeft = panel.getBoundingClientRect().left;
  if (currentLeft >= minLeft - 0.5) return true;
  const delta = minLeft - currentLeft;
  const styleLeft = Number.parseFloat(panel.style.left || '');
  if (Number.isFinite(styleLeft)) {
    panel.style.left = `${styleLeft + delta}px`;
    return true;
  }
  panel.style.left = `${minLeft}px`;
  return true;
}

/** 清理 transfer 面板上的一次性定位标记，避免下次展开残留 */
function resetTransferredDropdownLayoutMarks() {
  const nodes = document.querySelectorAll<HTMLElement>('.vxe-pulldown--panel');
  nodes.forEach((node) => {
    if (!node.querySelector('.advice-order-select-dropdown')) return;
    delete node.dataset.layoutReady;
    node.style.removeProperty('opacity');
  });
}

let dropdownLayoutObserver: MutationObserver | null = null;

/** 面板插入后先透明再一次性定位，避免先错位再跳回 */
function scheduleDropdownHostLayout() {
  if (!needsDropdownHostLayout()) return;

  const reveal = (panel: HTMLElement) => {
    if (panel.dataset.layoutReady === '1') return true;
    setImportantStyle(panel, 'opacity', '0');
    if (!applyDropdownHostLayout()) return false;
    panel.dataset.layoutReady = '1';
    setImportantStyle(panel, 'opacity', '1');
    return true;
  };

  const tryApply = () => {
    const panel = findTransferredDropdownPanel();
    if (!panel) return false;
    return reveal(panel);
  };

  if (tryApply()) return;

  dropdownLayoutObserver?.disconnect();
  dropdownLayoutObserver = new MutationObserver(() => {
    if (tryApply()) {
      dropdownLayoutObserver?.disconnect();
      dropdownLayoutObserver = null;
    }
  });
  dropdownLayoutObserver.observe(document.body, { childList: true, subtree: true });

  void nextTick(() => {
    if (tryApply()) {
      dropdownLayoutObserver?.disconnect();
      dropdownLayoutObserver = null;
    }
  });

  window.setTimeout(() => {
    tryApply();
    dropdownLayoutObserver?.disconnect();
    dropdownLayoutObserver = null;
  }, 120);
}

/** 中药对齐模式用更窄固定宽；撑满行尾时交给定位脚本 */
const dropdownPanelClass = computed(() => {
  const base =
    'advice-order-select-dropdown border border-[var(--el-border-color)] bg-[var(--el-bg-color)] px-2 pt-2 pb-1 shadow-[0_6px_16px_rgb(0_0_0_/_12%)]';
  if (props.dropdownAlignTriggerLeft) {
    return `${base} w-[680px] min-w-0 max-w-[min(100vw-48px,680px)]`;
  }
  if (props.dropdownFillToHostRight) {
    return `${base} w-full min-w-0 max-w-none`;
  }
  return `${base} w-[min(100vw-48px,920px)] min-w-[820px]`;
});

/** 仅收起选品列表，不关开立面板、不清已选药品 */
function closePopup() {
  if (!showPopup.value) return;
  showPopup.value = false;
}

/** 点击输入框打开下拉 */
function openPopup() {
  // 已展开再点：只重拉，勿 prepareOpenKeyword（否则会把正在输入的词打回旧药名）
  if (showPopup.value) {
    void loadOptions();
    return;
  }
  prepareOpenKeyword();
  showPopup.value = true;
}

/** 后缀箭头：关闭则直接关；打开则先准备检索态再展开 */
function togglePopup() {
  if (showPopup.value) {
    closePopup();
    return;
  }
  prepareOpenKeyword();
  showPopup.value = true;
}

/**
 * 嵌入态：点选品区外收起列表（分页/开关仍在宿主内，不会误关）。
 * 浮层态由 VxePulldown 自管，不在此处理。
 */
function onDocumentPointerDown(event: MouseEvent) {
  if (!props.useDialog || !showPopup.value) return;
  const host = rootHostRef.value;
  if (!host) return;
  const target = event.target;
  if (target instanceof Node && host.contains(target)) return;
  closePopup();
}

/** 嵌入态：Esc 只关列表 */
function onDocumentKeydown(event: KeyboardEvent) {
  if (!props.useDialog || !showPopup.value) return;
  if (event.key !== 'Escape') return;
  if (event.isComposing) return;
  event.preventDefault();
  closePopup();
}

onMounted(() => {
  document.addEventListener('mousedown', onDocumentPointerDown, true);
  document.addEventListener('keydown', onDocumentKeydown, true);
});

onBeforeUnmount(() => {
  document.removeEventListener('mousedown', onDocumentPointerDown, true);
  document.removeEventListener('keydown', onDocumentKeydown, true);
});

/** 下拉打开时绑定检索关键字；收起时回显已选名称（与 `select-table.vue` 同源，否则 `keyword` 不随输入变化、远程搜索不触发） */
const inputValue = computed({
  get() {
    if (!showPopup.value) {
      return selectedLabel.value;
    }
    // 已选且尚未手工改检索：继续显示药品名，防止打开瞬间空串触发 @clear
    if (
      props.keepSelectedLabelOnOpen &&
      props.modelValue &&
      !searchEdited.value &&
      !skipSelectedLabelSeed.value &&
      keyword.value === ''
    ) {
      return selectedLabel.value;
    }
    return keyword.value;
  },
  set(v: string) {
    markSearchingToReplaceSelection();
    keyword.value = v;
  },
});

const displayPlaceholder = computed(() => props.placeholder || '请输入编码、项目名称或商品名称');

/**
 * 列宽：
 * - 有厂家列（中药）：全部固定宽，避免名称弹性挤扁厂家
 * - 西药/耗材：项目名称 + 商品名称同档 minWidth 均分剩余宽；规格等短列固定
 */
const WESTERN_FLEX_PROPS = new Set(['name', 'merchandiseName']);

const gridColumns = computed(() => {
  const cols = props.columns;
  const hasFlexName = cols.some((c) => WESTERN_FLEX_PROPS.has(c.prop));
  const lockAllWidths = cols.some((c) => c.prop === 'manufacturer');
  return cols.map((column, index) => {
    const base = { field: column.prop, title: column.label, showOverflow: true as const };
    const prop = column.prop;
    // 无厂家：名称与商品名一起弹性；都没有时退回最后一列
    const flex =
      !lockAllWidths &&
      (hasFlexName ? WESTERN_FLEX_PROPS.has(prop) : index === cols.length - 1);
    if (prop === 'availableQuantity') {
      return { ...base, width: column.width, slots: { default: 'availableQuantity' } };
    }
    if (prop === 'manufacturer') {
      return {
        ...base,
        width: column.width,
        minWidth: column.width,
        slots: { default: 'manufacturer' },
      };
    }
    if (prop === 'merchandiseName') {
      return {
        ...base,
        ...(flex
          ? { minWidth: column.width ?? 180 }
          : { width: column.width, minWidth: column.width }),
        slots: { default: 'merchandiseName' },
      };
    }
    if (flex) {
      return { ...base, minWidth: column.width ?? 180 };
    }
    return { ...base, width: column.width };
  });
});

const gridOptions = reactive({
  autoResize: true,
  /** L2：border + 斑马（08 §12.4） */
  border: true,
  stripe: true,
  height: resolveDropdownGridHeight(0),
  rowConfig: {
    keyField: 'id',
    isHover: true,
    isCurrent: true,
    height: DROPDOWN_ROW_HEIGHT,
  },
  /** 分页改用表外 ElPagination（与 L2 / 全站统一），禁用 Vxe 内置条 */
  pagerConfig: {
    enabled: false,
  },
  data: [] as AdviceProductOption[],
});

const syncGridCurrentRow = async () => {
  await nextTick();
  const grid = gridRef.value;
  if (!grid || !showPopup.value) return;
  const rows = gridOptions.data;
  const idx = keyboardRowIndex.value;
  if (idx >= 0 && idx < rows.length) {
    const row = rows[idx];
    if (row) {
      await grid.setCurrentRow(row);
      await grid.scrollToRow(row);
    }
  } else {
    await grid.clearCurrentRow();
  }
};

/** 把 options 同步到表格并重置键盘高亮（库存过滤已在后端分页完成）。 */
function syncGridDataFromOptions() {
  gridOptions.data = options.value;
  gridOptions.height = resolveDropdownGridHeight(options.value.length);
  keyboardRowIndex.value = options.value.length > 0 ? 0 : -1;
}

const loadOptions = async () => {
  const generation = ++loadGeneration;
  loading.value = true;
  try {
    const positiveOnly = onlyPositiveStock.value === true;
    const result = await props.remoteMethod({
      pageNo: pageNo.value,
      pageSize: pageSize.value,
      keyword: keyword.value.trim(),
      productTableNames: productTableNamesForCategory(activeCategory.value),
      positiveQuantityOnly: positiveOnly,
    });
    // 关闭下拉或连续重开后丢弃过期响应，避免旧关键字结果盖住空白重搜
    if (generation !== loadGeneration) {
      return;
    }
    const parsed = parsePagedRowsFromApiData<AdviceProductOption>(result as unknown);
    // 后端 EXISTS 与展示口径偶发不一致时，按库存列同口径再滤掉 ≤0，保证开关所见即所得
    const list = positiveOnly
      ? parsed.content.filter((row) => !isAdviceCatalogZeroStock(row))
      : parsed.content;
    options.value = list;
    syncGridDataFromOptions();
    total.value = Math.max(parsed.totalCount, list.length);
  } finally {
    if (generation === loadGeneration) {
      loading.value = false;
    }
  }
  if (generation === loadGeneration) {
    await syncGridCurrentRow();
    // 仅撑满行尾模式需要在数据回填后重算宽度；对齐模式禁止二次校正（会跳一下）
    if (props.dropdownFillToHostRight) {
      scheduleDropdownHostLayout();
    }
  }
};

const debouncedLoad = useDebounceFn(loadOptions, 300);

function runFocusTriggerInput() {
  const tryFocus = () => {
    const input = triggerWrapRef.value?.querySelector<HTMLInputElement>('input');
    if (input) {
      input.focus({ preventScroll: true });
      return true;
    }
    return false;
  };
  requestAnimationFrame(() => {
    if (tryFocus()) return;
    window.setTimeout(() => {
      void tryFocus();
    }, 80);
  });
}

/** 聚焦选药检索框（供自动展开后键盘直接操作） */
async function focusTriggerInput() {
  await nextTick();
  runFocusTriggerInput();
}

/** 与上一次已响应的 expandNonce 对齐，避免重复展开或 0 占位触发 */
const lastHandledExpandNonce = ref(0);

watch(
  () => props.expandNonce ?? 0,
  async (n) => {
    if (n <= 0) return;
    if (n === lastHandledExpandNonce.value) return;
    lastHandledExpandNonce.value = n;
    const alreadyOpen = showPopup.value;
    // 剂量双击回车展开：短时吞掉紧随的 Enter，防止误选首行药品
    armEnterSelectGuard();
    prepareOpenKeyword();
    showPopup.value = true;
    // 已展开时 showPopup watch 不触发，需显式重拉（中药连续加药常见）
    if (alreadyOpen) {
      void loadOptions();
    }
    await focusTriggerInput();
    scheduleDropdownHostLayout();
  },
);

/** 头栏切换目录：打开下拉；已开则保持并重拉 */
const lastHandledReopenNonce = ref(0);

watch(
  () => props.reopenNonce ?? 0,
  async (n) => {
    if (n <= 0) return;
    if (n === lastHandledReopenNonce.value) return;
    lastHandledReopenNonce.value = n;
    openPopup();
    await focusTriggerInput();
  },
);

/** 与上一次已响应的 focusTriggerNonce 对齐 */
const lastHandledFocusTriggerNonce = ref(0);

watch(
  () => props.focusTriggerNonce ?? 0,
  async (n) => {
    if (n <= 0) return;
    if (n === lastHandledFocusTriggerNonce.value) return;
    lastHandledFocusTriggerNonce.value = n;
    showPopup.value = false;
    await nextTick();
    runFocusTriggerInput();
  },
);

watch(
  () => showPopup.value,
  (visible) => {
    if (visible) {
      pageNo.value = 1;
      // Enter 等未走 prepareOpenKeyword 的入口：按模式补齐检索态
      if (props.keepSelectedLabelOnOpen) {
        if (
          props.modelValue &&
          !searchEdited.value &&
          !keyword.value &&
          !skipSelectedLabelSeed.value
        ) {
          const label = selectedLabel.value;
          if (label) {
            keyword.value = label;
          }
        }
      } else if (keyword.value || options.value.length > 0 || activeCategory.value !== 'ALL') {
        // 非 prepareOpenKeyword 入口打开时，中药仍强制空白重搜
        resetEphemeralSearchState();
      }
      void loadOptions();
      scheduleDropdownHostLayout();
      return;
    }
    // 关闭：作废在途请求；中药额外清掉旧列表，避免下次先闪空/旧结果
    loadGeneration += 1;
    dropdownLayoutObserver?.disconnect();
    dropdownLayoutObserver = null;
    resetTransferredDropdownLayoutMarks();
    keyword.value = '';
    searchEdited.value = false;
    onlyPositiveStock.value = true;
    keyboardRowIndex.value = -1;
    if (!props.keepSelectedLabelOnOpen) {
      options.value = [];
      gridOptions.data = [];
      total.value = 0;
      activeCategory.value = 'ALL';
    }
    void nextTick(() => gridRef.value?.clearCurrentRow());
  },
);

watch(
  () => activeCategory.value,
  () => {
    pageNo.value = 1;
    if (showPopup.value) loadOptions();
  },
);

watch(keyword, () => {
  pageNo.value = 1;
  if (showPopup.value) debouncedLoad();
});

watch(onlyPositiveStock, () => {
  if (!showPopup.value) return;
  // 开关变更须重新请求后端分页，禁止只筛当前页
  pageNo.value = 1;
  void loadOptions();
});

/** 选品：零库存拦截并提示，不关闭下拉、不回写选中项 */
const handleSelect = ({ row }: { row: AdviceProductOption }) => {
  if (isAdviceCatalogZeroStock(row)) {
    ElMessage.warning(`${String(row.name ?? '该药品')}库存不足，无法开立`);
    return;
  }
  emit('update:modelValue', row.id);
  emit('select', row);
  showPopup.value = false;
};

const handleInputKeydown = (params: { $event: KeyboardEvent }) => {
  const e = params.$event;
  if (e.isComposing) return;
  if (e.key === 'Escape' && showPopup.value) {
    e.preventDefault();
    closePopup();
    return;
  }
  if (e.key === 'Enter' && !showPopup.value) {
    e.preventDefault();
    // 回车刚展开时同样防抖，避免连按直接选中首行
    armEnterSelectGuard();
    openPopup();
    return;
  }
  if (!showPopup.value) return;
  const len = gridOptions.data.length;
  if (!len) return;

  if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
    e.preventDefault();
    // 用户已主动上下选择，解除误选防抖
    enterSelectGuardUntil = 0;
    let next = keyboardRowIndex.value;
    if (next < 0 || next >= len) {
      next = e.key === 'ArrowDown' ? 0 : len - 1;
    } else if (e.key === 'ArrowDown') {
      next = Math.min(len - 1, next + 1);
    } else {
      next = Math.max(0, next - 1);
    }
    keyboardRowIndex.value = next;
    void syncGridCurrentRow();
    return;
  }

  if (e.key === 'Enter') {
    e.preventDefault();
    if (isEnterSelectGuarded()) return;
    let idx = keyboardRowIndex.value;
    if (idx < 0 || idx >= len) idx = 0;
    const row = gridOptions.data[idx];
    if (row) handleSelect({ row });
  }
};

/** 翻页（ElPagination，与 L2ListShell 同构） */
function handlePagerCurrentChange(page: number) {
  pageNo.value = page;
  void loadOptions();
}

/** 改每页条数：回第 1 页（08 §3） */
function handlePagerSizeChange(size: number) {
  pageSize.value = size;
  pageNo.value = 1;
  void loadOptions();
}

/**
 * 清空按钮：开立编辑卡已选药品时只清检索词，保留 selectedId 与下方明细表单；
 * 其它场景仍清空选中项。
 */
function handleInputClear() {
  if (props.useDialog) {
    if (showPopup.value && props.keepSelectedLabelOnOpen && props.modelValue) {
      markSearchingToReplaceSelection();
      keyword.value = '';
      pageNo.value = 1;
      loadOptions();
      return;
    }
    keyword.value = '';
    showPopup.value = false;
    emit('update:modelValue', '');
    return;
  }
  if (props.keepSelectedLabelOnOpen && props.modelValue) {
    markSearchingToReplaceSelection();
    keyword.value = '';
    pageNo.value = 1;
    showPopup.value = true;
    loadOptions();
    return;
  }
  keyword.value = '';
  showPopup.value = false;
  emit('update:modelValue', '');
}
</script>

<template>
  <div
    ref="rootHostRef"
    class="advice-order-select-trigger-host min-w-0"
    :class="{ 'advice-order-select-trigger-host--embedded': useDialog }"
  >
    <!-- 行内嵌入：检索行 + 库存；列表可 Esc / 点外侧 / 收起，不关开立面板 -->
    <template v-if="useDialog">
      <div class="advice-order-select-toolbar">
        <div ref="triggerWrapRef" class="advice-order-select-input-wrap relative min-w-0 flex-1">
          <span class="advice-order-select-search-ico" aria-hidden="true">
            <ElIcon :size="16">
              <Search />
            </ElIcon>
          </span>
          <VxeInput
            v-model="inputValue"
            clearable
            class="advice-order-select-vxe-input w-full"
            :placeholder="displayPlaceholder"
            @click="openPopup"
            @clear="handleInputClear"
            @suffix-click="togglePopup"
            @keydown="handleInputKeydown"
          />
        </div>
        <div
          v-if="activeCategory !== 'SERVICE'"
          class="advice-order-select-dropdown__stock"
        >
          <span class="whitespace-nowrap">只看库存&gt;0</span>
          <ElSwitch v-model="onlyPositiveStock" />
        </div>
        <ElButton
          v-if="showPopup"
          link
          type="primary"
          class="advice-order-select-collapse-btn shrink-0"
          @click="closePopup"
        >
          收起
        </ElButton>
        <div class="advice-order-select-toolbar__extra shrink-0">
          <slot name="after-search" />
        </div>
      </div>
      <div v-show="showPopup" class="advice-order-select-embedded-panel advice-order-select-grid--l2">
        <div v-if="showCategoryTabs" class="advice-order-select-dropdown__toolbar">
          <div class="advice-order-select-dropdown__tabs">
            <ElButton
              v-for="tab in ADVICE_CATEGORY_TABS"
              :key="tab.code"
              :type="activeCategory === tab.code ? 'primary' : 'default'"
              @click="activeCategory = tab.code"
            >
              {{ tab.label }}
            </ElButton>
          </div>
        </div>
        <VxeGrid
          ref="gridRef"
          v-bind="gridOptions"
          :columns="gridColumns"
          :loading="loading"
          @cell-click="handleSelect"
        >
          <template #availableQuantity="{ row }">
            <span
              :class="{
                'advice-order-select-stock-zero': isAdviceCatalogZeroStock(row),
              }"
            >
              {{ formatAdviceCatalogStockCellText(row) }}
            </span>
          </template>
          <template #manufacturer="{ row }">
            <span>{{ String(row.manufacturer ?? '').trim() || '—' }}</span>
          </template>
          <template #merchandiseName="{ row }">
            <span>{{ String(row.merchandiseName ?? '').trim() || '—' }}</span>
          </template>
        </VxeGrid>
        <div class="advice-order-select-pager">
          <div class="advice-order-select-pager__total">共 {{ total }} 条</div>
          <div class="advice-order-select-pager__ops">
            <span class="advice-order-select-pager__pages">{{ pageCountText }}</span>
            <ElPagination
              :current-page="pageNo"
              :page-size="pageSize"
              :page-sizes="[...pageSizes]"
              :total="total"
              layout="sizes, prev, pager, next, jumper"
              @current-change="handlePagerCurrentChange"
              @size-change="handlePagerSizeChange"
            />
          </div>
        </div>
      </div>
    </template>

    <!-- 浮层下拉：中药等贴边定位 -->
    <VxePulldown v-else v-model="showPopup" transfer :z-index="6000">
      <template #default>
        <div ref="triggerWrapRef" class="advice-order-select-input-wrap relative w-full">
          <span class="advice-order-select-search-ico" aria-hidden="true">
            <ElIcon :size="16">
              <Search />
            </ElIcon>
          </span>
          <VxeInput
            v-model="inputValue"
            clearable
            class="advice-order-select-vxe-input w-full"
            :placeholder="displayPlaceholder"
            @click="openPopup"
            @clear="handleInputClear"
            @suffix-click="togglePopup"
            @keydown="handleInputKeydown"
          />
        </div>
      </template>
      <template #dropdown>
        <div :class="[dropdownPanelClass, 'advice-order-select-grid--l2']">
          <div class="advice-order-select-dropdown__toolbar">
            <div v-if="showCategoryTabs" class="advice-order-select-dropdown__tabs">
              <ElButton
                v-for="tab in ADVICE_CATEGORY_TABS"
                :key="tab.code"
                :type="activeCategory === tab.code ? 'primary' : 'default'"
                @click="activeCategory = tab.code"
              >
                {{ tab.label }}
              </ElButton>
            </div>
            <div class="advice-order-select-dropdown__stock">
              <span class="whitespace-nowrap">只看库存&gt;0</span>
              <ElSwitch v-model="onlyPositiveStock" />
            </div>
          </div>
          <VxeGrid
            ref="gridRef"
            v-bind="gridOptions"
            :columns="gridColumns"
            :loading="loading"
            @cell-click="handleSelect"
          >
            <template #availableQuantity="{ row }">
              <span
                :class="{
                  'advice-order-select-stock-zero': isAdviceCatalogZeroStock(row),
                }"
              >
                {{ formatAdviceCatalogStockCellText(row) }}
              </span>
            </template>
            <template #manufacturer="{ row }">
              <span>{{ String(row.manufacturer ?? '').trim() || '—' }}</span>
            </template>
            <template #merchandiseName="{ row }">
              <span>{{ String(row.merchandiseName ?? '').trim() || '—' }}</span>
            </template>
          </VxeGrid>
          <div class="advice-order-select-pager">
            <div class="advice-order-select-pager__total">共 {{ total }} 条</div>
            <div class="advice-order-select-pager__ops">
              <span class="advice-order-select-pager__pages">{{ pageCountText }}</span>
              <ElPagination
                :current-page="pageNo"
                :page-size="pageSize"
                :page-sizes="[...pageSizes]"
                :total="total"
                layout="sizes, prev, pager, next, jumper"
                @current-change="handlePagerCurrentChange"
                @size-change="handlePagerSizeChange"
              />
            </div>
          </div>
        </div>
      </template>
    </VxePulldown>
  </div>
</template>

<style scoped>
.advice-order-select-trigger-host {
  width: 400px;
  max-width: 100%;
  box-sizing: border-box;
}

/* 开立卡行内：通栏，结果表跟在检索行下方 */
.advice-order-select-trigger-host--embedded {
  width: 100%;
  max-width: 100%;
  padding: 0;
  border: none;
  background: transparent;
}

.advice-order-select-toolbar {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
  padding-bottom: 6px;
}

.advice-order-select-toolbar__extra {
  display: inline-flex;
  align-items: center;
}

.advice-order-select-embedded-panel {
  margin-top: 0;
  padding: 0;
  border: none;
  border-top: 1px solid #b0b5bf;
  background: #fff;
  color: var(--el-text-color-primary);
  box-sizing: border-box;
}

/* 选品表：对齐 L2 细皮（08 §12.4 / §12.5） */
.advice-order-select-grid--l2 {
  --l2-line: #b0b5bf;
  --l2-table-header-bg: #f5f7fa;
  --l2-table-header-color: #303133;
  --l2-table-body-bg: #fff;
}

.advice-order-select-grid--l2 :deep(.vxe-grid),
.advice-order-select-grid--l2 :deep(.vxe-table) {
  width: 100%;
  --vxe-ui-table-border-color: var(--l2-line);
  --vxe-ui-table-header-background-color: var(--l2-table-header-bg);
  --vxe-ui-table-header-font-color: var(--l2-table-header-color);
  --vxe-ui-table-body-background-color: var(--l2-table-body-bg);
  --vxe-table-border-color: var(--l2-line);
  --vxe-table-header-background-color: var(--l2-table-header-bg);
  --vxe-table-header-font-color: var(--l2-table-header-color);
}

.advice-order-select-grid--l2 :deep(.vxe-header--column) {
  background-color: var(--l2-table-header-bg) !important;
  color: var(--l2-table-header-color) !important;
  font-weight: 600 !important;
  font-size: 13px;
  border-color: var(--l2-line) !important;
}

.advice-order-select-grid--l2 :deep(.vxe-body--column) {
  font-size: 13px;
  color: var(--el-text-color-primary) !important;
  border-color: var(--l2-line) !important;
}

.advice-order-select-grid--l2 :deep(.vxe-table--border-line) {
  display: block !important;
}

.advice-order-select-grid--l2 :deep(.vxe-body--row.row--hover .vxe-body--column) {
  background-color: color-mix(in srgb, var(--el-color-primary) 6%, #fff) !important;
}

.advice-order-select-grid--l2 :deep(.vxe-body--row.row--current .vxe-body--column) {
  background-color: color-mix(in srgb, var(--el-color-primary) 12%, #fff) !important;
}

/* 分页：与 L2ListShell 同构（左总数 / 右总页数+条数+翻页+前往） */
.advice-order-select-pager {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 6px 8px;
  padding: 4px 8px;
  border-top: 1px solid #b0b5bf;
  background: #fff;
}

.advice-order-select-pager__total {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 500;
}

.advice-order-select-pager__ops {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.advice-order-select-pager__pages {
  color: var(--el-text-color-regular);
  font-size: 13px;
}

.advice-order-select-pager :deep(.el-pagination) {
  flex-wrap: wrap;
  justify-content: flex-end;
}

.advice-order-select-pager :deep(.el-pagination button),
.advice-order-select-pager :deep(.el-pager li) {
  min-width: 28px;
  height: 28px;
  margin: 0 2px;
  border: 1px solid #b0b5bf;
  border-radius: 4px;
  background: #fff !important;
  color: var(--el-text-color-regular);
  line-height: 26px;
}

.advice-order-select-pager :deep(.el-pager li.is-active) {
  border-color: var(--el-color-primary);
  background: color-mix(in srgb, var(--el-color-primary) 10%, #fff) !important;
  color: var(--el-color-primary);
  font-weight: 600;
}

.advice-order-select-pager :deep(.el-pagination button:hover:not(:disabled)),
.advice-order-select-pager :deep(.el-pager li:hover) {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
}

.advice-order-select-pager :deep(.el-pagination__sizes .el-select__wrapper),
.advice-order-select-pager :deep(.el-pagination__editor .el-input__wrapper) {
  box-shadow: 0 0 0 1px #b0b5bf inset !important;
}

.advice-order-select-trigger-host :deep(.vxe-pulldown) {
  display: block !important;
  width: 100% !important;
  max-width: 100%;
  min-width: 0;
  box-sizing: border-box;
}

.advice-order-select-trigger-host :deep(.vxe-pulldown--content) {
  display: block;
  width: 100%;
}

.advice-order-select-input-wrap :deep(.vxe-input) {
  width: 100% !important;
  max-width: 100%;
  min-width: 0 !important;
  box-sizing: border-box;
  /* 09 §2.4：检索框默认边与全站控件边同一档 */
  border-color: #b0b5bf !important;
}

.advice-order-select-input-wrap :deep(.vxe-input:not(.is--disabled):hover) {
  border-color: var(--el-color-primary-light-5) !important;
}

.advice-order-select-input-wrap :deep(.vxe-input.is--active),
.advice-order-select-input-wrap :deep(.vxe-input:focus-within) {
  border-color: var(--el-color-primary) !important;
}

.advice-order-select-input-wrap :deep(.vxe-input--inner),
.advice-order-select-input-wrap :deep(input) {
  padding-left: 30px;
  color: var(--el-text-color-primary);
}

.advice-order-select-search-ico {
  pointer-events: none;
  position: absolute;
  top: 50%;
  left: 10px;
  z-index: 1;
  display: inline-flex;
  color: var(--el-text-color-primary);
  transform: translateY(-50%);
}

.advice-order-select-dropdown {
  border: 1px solid #b0b5bf;
  border-radius: 6px;
  background: #fff;
  color: var(--el-text-color-primary);
}

.advice-order-select-dropdown__toolbar {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  min-width: 0;
}

.advice-order-select-dropdown__tabs {
  display: inline-flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 4px;
  min-width: 0;
}

.advice-order-select-dropdown__stock {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 6px;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 500;
}

.advice-order-select-dropdown__toolbar .advice-order-select-dropdown__stock {
  margin-left: auto;
}

.advice-order-select-stock-zero {
  color: var(--el-color-danger);
  font-weight: 500;
}
</style>
