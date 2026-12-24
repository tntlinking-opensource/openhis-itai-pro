<script setup lang="ts">
import type {
  DailySettlementChannelRowDto,
  DailySettlementSummaryDto,
  LoadOutpatientDailySettlementPageInitResponse,
  OutpatientCashierSettlementHistoryItemDto,
  OutpatientDailySettlementPatientSummaryDto,
  PreviewOutpatientDailySettlementResponse,
} from '#/api/outpatient/daily-settlement';
import type { ApiOptionItem } from '#/types/api-response';

import { computed, onActivated, onMounted, reactive, ref, watch } from 'vue';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

import dayjs from 'dayjs';
import {
  ElAlert,
  ElButton,
  ElCard,
  ElDatePicker,
  ElDialog,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTabPane,
  ElTable,
  ElTableColumn,
  ElTabs,
  ElTooltip,
} from 'element-plus';

import {
  exportOutpatientDailySettlementPatientSummariesApi,
  exportOutpatientDailySettlementSummaryApi,
  loadOutpatientCashierSettlementVoucherApi,
  loadOutpatientDailySettlementPageInitApi,
  normalizePreviewOutpatientDailySettlementResponse,
  pageOutpatientCashierSettlementHistoryApi,
  previewOutpatientDailySettlementApi,
  submitOutpatientDailySettlementApi,
  withdrawOutpatientDailySettlementApi,
} from '#/api/outpatient/daily-settlement';
import DailySettlementHandoverDialog from '#/components/charge/daily-settlement-handover-dialog.vue';
import DailySettlementSummaryPanel from '#/components/charge/daily-settlement-summary-panel.vue';
import { usePrintClientWarmup } from '#/composables/use-print-client-warmup';
import { useRequest } from '#/hooks/use-request';
import { useAuthStore } from '#/store/auth';
import { downloadBinaryExportFile } from '#/utils/export/download-binary-export';
import { buildDefaultDateTimeRangeShortcuts } from '#/utils/format/date-picker-shortcuts';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { printDailySettlement } from '#/utils/print/print-daily-settlement';

defineOptions({
  name: 'ChargeOpDailySettlement',
});

usePrintClientWarmup();

/** 费用性质 / 院点款员「全部」哨兵（请求时不传具体 id，后端按窗内收费人收窄） */
const FILTER_ALL_VALUE = '__ALL__';
/** 待审交账状态码（撤回仅允许此态） */
const SETTLEMENT_STATUS_SUBMITTED = 'SUBMITTED';

interface SummaryItem {
  label: string;
  value: string;
}

interface QueryFormState {
  dateRange: [string, string];
  expenseProperty: string;
  /** 多选收款人软筛；空数组表示不按人过滤 */
  cashierIds: string[];
}

const authStore = useAuthStore();

/** 当天 00:00:00（每次调用现算，避免跨日后仍用首次进入的起点） */
const resolveTodayStart = () => dayjs().startOf('day').format('YYYY-MM-DD HH:mm:ss');
/** 当前时刻（每次调用现算） */
const nowEnd = () => dayjs().format('YYYY-MM-DD HH:mm:ss');
/** 日结时间查询：展开面板默认快捷时间范围（含时分秒） */
const dateTimeRangeShortcuts = buildDefaultDateTimeRangeShortcuts();
const queryForm = reactive<QueryFormState>({
  dateRange: [resolveTodayStart(), nowEnd()],
  expenseProperty: FILTER_ALL_VALUE,
  cashierIds: [],
});
/** 首屏 onMounted 完成前跳过 onActivated，避免 keep-alive 下重复 init/查询 */
const pageReady = ref(false);
/**
 * 用户是否在日期控件上手动改过日结时间。
 * 为 true 时「查询」不再把结束时刻刷成当前，避免冲掉今天内人工选的时段。
 */
const dateRangeManuallyEdited = ref(false);

const pageInit = ref<LoadOutpatientDailySettlementPageInitResponse | null>(null);
const previewResult = ref<null | PreviewOutpatientDailySettlementResponse>(null);
const hasQueried = ref(false);
const printSubmitting = ref(false);
/** 导出日结单进行中（按钮 loading + 防连点） */
const exportSettlementLoading = ref(false);
/** 导出患者分项进行中（按钮 loading + 防连点） */
const exportPatientLoading = ref(false);
/** 结果区 Tab：日结合计 / 患者分项（只读统计，不影响交账） */
const resultTab = ref<'summary' | 'patient'>('summary');
const handoverDialogVisible = ref(false);
const historyDialogVisible = ref(false);
const historyItems = ref<OutpatientCashierSettlementHistoryItemDto[]>([]);
const historyLoading = ref(false);
const historyReprintLoadingId = ref<string>('');
const historyWithdrawLoadingId = ref<string>('');

const { run: runInit, loading: initLoading } = useRequest(
  loadOutpatientDailySettlementPageInitApi,
  {
    manual: true,
    showErrorMessage: true,
  },
);
const { run: runPreview, loading: queryLoading } = useRequest(previewOutpatientDailySettlementApi, {
  manual: true,
  showErrorMessage: true,
});
const { run: runSubmit, loading: submitLoading } = useRequest(submitOutpatientDailySettlementApi, {
  manual: true,
});
const { run: runWithdraw, loading: withdrawLoading } = useRequest(
  withdrawOutpatientDailySettlementApi,
  {
    manual: true,
    onSuccess: () => {
      ElMessage.success('撤回成功');
    },
  },
);

const expensePropertyOptions = computed<ApiOptionItem[]>(() => {
  const options = pageInit.value?.expensePropertyOptions ?? [];
  return [{ label: '全部', value: FILTER_ALL_VALUE }, ...options];
});

/** 款员下拉：页初始化为 ROLE_CASHIER 岗池，查询后再并入本窗有流水的人 */
const cashierOptions = ref<ApiOptionItem[]>([]);

/**
 * 是否选中院点「全部」哨兵（不传 cashierIds，后端按当天收过费的人汇总）。
 *
 * @param ids 当前多选值
 */
function isAllCashiersFilter(ids: string[]): boolean {
  return ids.length === 1 && ids[0] === FILTER_ALL_VALUE;
}

/** 当前下拉选项中的真实收款人 id（保序；不含「全部」哨兵） */
function listCashierOptionIds(): string[] {
  return cashierOptions.value.map((item) => preserveApiIdForRequest(item.value)).filter(Boolean);
}

/** 是否勾选了当前选项列表中的全部真实人（仅展示用） */
const isAllSelectedCashiers = computed(() => {
  const selected = queryForm.cashierIds.filter((id) => id !== FILTER_ALL_VALUE);
  const allValues = listCashierOptionIds();
  return allValues.length > 0 && allValues.every((value) => selected.includes(value));
});

const selectedCashierLabel = computed(() => {
  const selected = queryForm.cashierIds;
  if (selected.length === 0) {
    return '—';
  }
  // 院点显式「全部」：打印/导出款员名用「全部」，与逐人加总同域
  if (isAllCashiersFilter(selected)) {
    return '全部';
  }
  if (isAllSelectedCashiers.value) {
    return (
      selected
        .filter((id) => id !== FILTER_ALL_VALUE)
        .map((id) => cashierOptions.value.find((item) => item.value === id)?.label?.trim())
        .filter(Boolean)
        .join('、') || '—'
    );
  }
  const labels = selected
    .filter((id) => id !== FILTER_ALL_VALUE)
    .map((id) => cashierOptions.value.find((item) => item.value === id)?.label?.trim())
    .filter(Boolean);
  return labels.length > 0 ? labels.join('、') : '—';
});

const hasGapHardBlock = computed(() =>
  Boolean(previewResult.value?.gapHardBlockEarliestAt?.trim()),
);

const gapHardBlockMessage = computed(
  () =>
    previewResult.value?.gapHardBlockMessage?.trim() ||
    (hasGapHardBlock.value ? '存在漏交硬栏，请调整日结时间起点后再提交' : ''),
);

const gapSoftWarnCount = computed(() => previewResult.value?.gapSoftWarnCount ?? 0);

const canSubmitSettlement = computed(() => {
  const count = previewResult.value?.paymentCount ?? 0;
  // 漏交硬栏仅提示 + 提交 Gate；不禁用「确认交账」入口与弹窗勾选（恢复点开弹窗→勾选→确认）
  return hasQueried.value && count > 0 && !queryLoading.value && !submitLoading.value;
});

/** 患者分项块（与合计同源；只读；不含预交金） */
const patientSummaries = computed<OutpatientDailySettlementPatientSummaryDto[]>(
  () => previewResult.value?.patientSummaries ?? [],
);

const hasPatientSummaryDisplay = computed(
  () => hasQueried.value && patientSummaries.value.length > 0,
);

/**
 * 当前 Tab 可打印。
 * 患者分项：已查询即可点（打印前按所选时间窗补装分项）；禁止因本地未装分项而只能打当日。
 */
const canPrintSettlement = computed(() => {
  if (queryLoading.value || printSubmitting.value) {
    return false;
  }
  // 患者分项：跟所选窗重查即可，不要求页面上已有分项块
  if (resultTab.value === 'patient') {
    return hasQueried.value;
  }
  return hasSummaryDisplay.value;
});

/**
 * 患者分项导出：已查询即可（导出走后端同筛重算，不依赖当前 Tab 是否已装分项）。
 */
const canExportPatientSummaries = computed(
  () => hasQueried.value && !exportPatientLoading.value && !queryLoading.value,
);

/**
 * 组装患者分项块标题：姓名 + 门诊号 + 结算单号 + 收费日期 + 是否住院（不带患者序号）。
 *
 * @param block 患者分项块（一行一结算单）
 */
function formatPatientBlockTitle(block: OutpatientDailySettlementPatientSummaryDto): string {
  const name = block.patientName?.trim() || '未知患者';
  const busNo = block.encounterBusNo?.trim() || '—';
  const paymentBusNo = block.paymentBusNo?.trim() || '—';
  const chargeDate = block.chargeDate?.trim() || '—';
  let hospitalized = block.hospitalizedText?.trim() || '';
  // 后端文案缺失时按布尔回落，保证标题始终可读
  if (!hospitalized) {
    if (block.hospitalized) {
      hospitalized = '是';
    } else {
      hospitalized = '否';
    }
  }
  return `${name}　门诊号：${busNo}　结算单号：${paymentBusNo}　收费日期：${chargeDate}　是否住院：${hospitalized}`;
}

/**
 * 将渠道行与汇总字段拆成多列网格，便于日结单式展示（非表格）。
 *
 * @param items 待分列项
 * @param size 每列容量
 */
function chunkItems<T>(items: T[], size: number): T[][] {
  const rows: T[][] = [];
  for (let i = 0; i < items.length; i += size) {
    rows.push(items.slice(i, i + size));
  }
  return rows;
}

// 格式化渠道汇总行：后端返回 category + amount + unit。
function formatChannelRow(row: DailySettlementChannelRowDto): SummaryItem {
  const amount = row.amount ?? '0.00';
  const unit = row.unit ?? '元';
  return {
    label: row.category?.trim() || '—',
    value: `${amount} ${unit}`,
  };
}

const resolvedSummary = computed<DailySettlementSummaryDto | undefined>(
  () => previewResult.value?.summary,
);

const channelSummaryColumns = computed<SummaryItem[][]>(() => {
  const rows = previewResult.value?.rows ?? [];
  const items = rows.map((row) => formatChannelRow(row));
  return chunkItems(items, 4);
});

const hasFinTypeDisplay = computed(
  () => hasQueried.value && channelSummaryColumns.value.length > 0,
);

const hasSummaryDisplay = computed(() => {
  const summary = resolvedSummary.value;
  if (!summary) {
    return false;
  }
  return Boolean(
    summary.totalIncome !== undefined ||
      summary.expenseNatureSummaries?.length ||
      summary.summaryRows?.length,
  );
});

const headerDateRangeText = computed(() => {
  const summaryRange = resolvedSummary.value?.dateRange;
  if (summaryRange) {
    return String(summaryRange);
  }
  const [from, to] = queryForm.dateRange;
  return from && to ? (from === to ? from : `${from} ~ ${to}`) : '—';
});

const paymentCountText = computed(() => {
  if (!hasQueried.value) {
    return '—';
  }
  return String(previewResult.value?.paymentCount ?? 0);
});

/** 总收入是否为 0（优先 handoverSummary，含 0 元收费、一收一退抵净场景）。 */
const isZeroNetIncome = computed(() => {
  const incomeText =
    previewResult.value?.handoverSummary?.totalIncome ?? resolvedSummary.value?.totalIncome;
  if (!incomeText) {
    return false;
  }
  const income = Number.parseFloat(incomeText);
  return !Number.isNaN(income) && income === 0;
});

/** 将后端默认日结时间规范为 YYYY-MM-DD HH:mm:ss（结束默认当前时刻）。 */
function normalizeDateTimeBound(raw: null | string | undefined, bound: 'end' | 'start') {
  const text = String(raw ?? '').trim();
  if (!text) {
    return bound === 'start' ? resolveTodayStart() : nowEnd();
  }
  const parsed = dayjs(text);
  if (!parsed.isValid()) {
    return bound === 'start' ? resolveTodayStart() : nowEnd();
  }
  if (/^\d{4}-\d{2}-\d{2}$/.test(text)) {
    if (bound === 'start') {
      return parsed.startOf('day').format('YYYY-MM-DD HH:mm:ss');
    }
    return parsed.isSame(dayjs(), 'day')
      ? nowEnd()
      : parsed.endOf('day').format('YYYY-MM-DD HH:mm:ss');
  }
  return parsed.format('YYYY-MM-DD HH:mm:ss');
}

/**
 * 默认进行中日窗：把结束时刻刷新为当前时间。
 * 人工改过日期（含今天内某时段、历史日）时不改，按所选区间查询。
 */
function refreshQueryEndToNow() {
  if (dateRangeManuallyEdited.value) {
    return;
  }
  const [from] = queryForm.dateRange ?? [];
  if (!from) {
    return;
  }
  queryForm.dateRange = [from, nowEnd()];
}

/** 解析当前交账科室 orgId。 */
function resolveOrgIdForRequest(): string | undefined {
  return preserveApiIdForRequest(authStore.getSelectedOrganization());
}

/**
 * 组装收款人软筛：院点「全部」或空选 → 不传 cashierIds（后端按窗内收费人收窄）。
 */
function buildCashierFilterPayload() {
  if (queryForm.cashierIds.includes(FILTER_ALL_VALUE)) {
    return { cashierIds: undefined as string[] | undefined };
  }
  const cashierIds = queryForm.cashierIds
    .map((id) => preserveApiIdForRequest(id))
    .filter((id): id is string => Boolean(id));
  return {
    cashierIds: cashierIds.length > 0 ? cashierIds : undefined,
  };
}

/**
 * 组装日结预览请求。
 *
 * @param includePatientSummaries 是否装配患者分项（默认跟当前 Tab）
 */
function buildPreviewRequest(includePatientSummaries?: boolean) {
  const [dateFrom, dateTo] = queryForm.dateRange;
  const orgId = resolveOrgIdForRequest();
  // 未显式指定时：当前在「患者分项」Tab 才请求装配，避免月窗默认全算
  let needPatientSummaries = includePatientSummaries;
  if (needPatientSummaries === undefined) {
    needPatientSummaries = resultTab.value === 'patient';
  }
  return {
    dateFrom,
    dateTo,
    orgId: orgId ?? '',
    ...buildCashierFilterPayload(),
    expenseProperty:
      queryForm.expenseProperty === FILTER_ALL_VALUE
        ? undefined
        : queryForm.expenseProperty?.trim() || undefined,
    includePatientSummaries: needPatientSummaries,
  };
}

// 加载页初始化数据并回填默认筛选项。
async function loadPageInit() {
  const data = await runInit();
  pageInit.value = data;
  queryForm.dateRange = [normalizeDateTimeBound(data.defaultDateFrom, 'start'), nowEnd()];
  dateRangeManuallyEdited.value = false;
  queryForm.expenseProperty = FILTER_ALL_VALUE;
  // 款员岗池先入下拉；空选，查询后再带出本窗收费人
  cashierOptions.value = normalizeCashierOptions(data.cashierOptions);
  queryForm.cashierIds = [];
}

/** 收款人变更触发查询时，跳过程序化回填引起的二次查询 */
const skipCashierChangeSearch = ref(false);

/**
 * 款员岗池与本窗有流水的人合并入下拉。
 * 空选且本窗有人时自动带出本窗的人。
 */
function syncCashierOptionsFromPreview(data: null | PreviewOutpatientDailySettlementResponse) {
  const fromWindow = normalizeCashierOptions(data?.practitionerOptions);
  const windowIds = fromWindow.map((item) => item.value);
  const merged = new Map<string, ApiOptionItem>();
  for (const item of normalizeCashierOptions(pageInit.value?.cashierOptions)) {
    merged.set(item.value, item);
  }
  for (const item of fromWindow) {
    if (!merged.has(item.value)) {
      merged.set(item.value, item);
    }
  }
  cashierOptions.value = [...merged.values()];
  const allowed = new Set(cashierOptions.value.map((item) => item.value));
  // 已选中若不在下拉则剔除；产品空选且本窗有人时自动带出本窗的人，不把整个款员岗池选上
  if (queryForm.cashierIds.length > 0) {
    const retained = queryForm.cashierIds.filter(
      (id) => id === FILTER_ALL_VALUE || allowed.has(id),
    );
    if (retained.length !== queryForm.cashierIds.length) {
      skipCashierChangeSearch.value = true;
      queryForm.cashierIds = retained;
    }
  } else if (windowIds.length > 0) {
    skipCashierChangeSearch.value = true;
    queryForm.cashierIds = windowIds;
  }
}

/** 下拉值统一成字符串主键，避免 Long 精度丢失 */
function normalizeCashierOptions(source: ApiOptionItem[] | undefined): ApiOptionItem[] {
  const options: ApiOptionItem[] = [];
  for (const item of source ?? []) {
    const key = preserveApiIdForRequest(item.value);
    if (!key) {
      continue;
    }
    options.push({ ...item, value: key });
  }
  return options;
}

/** 改日期后查询：清空已选收款人再查，便于空选路径自动带出本窗收费人。 */
function handleDateRangeChange() {
  dateRangeManuallyEdited.value = true;
  queryForm.cashierIds = [];
  void handleSearch();
}

/** 收款人下拉变更：空选亦可查；程序化带出时不重查 */
function handleCashierIdsChange() {
  if (skipCashierChangeSearch.value) {
    skipCashierChangeSearch.value = false;
    return;
  }
  void handleSearch();
}

// 按当前筛选条件查询未交账汇总。
/**
 * 执行日结查询。
 *
 * @param options.includePatientSummaries 覆盖是否装配患者分项
 */
async function handleSearch(options?: { includePatientSummaries?: boolean }) {
  const [dateFrom, dateTo] = queryForm.dateRange;
  if (!dateFrom || !dateTo) {
    ElMessage.warning('请选择日结时间');
    return;
  }
  if (!resolveOrgIdForRequest()) {
    ElMessage.warning('请先选择交账科室');
    return;
  }
  try {
    const request = buildPreviewRequest(options?.includePatientSummaries);
    const raw = await runPreview(request);
    const normalized = normalizePreviewOutpatientDailySettlementResponse(
      raw as DailySettlementSummaryDto & PreviewOutpatientDailySettlementResponse,
    );
    previewResult.value = normalized;
    // 按时间窗带出本窗收费人，供后续可选软筛
    syncCashierOptionsFromPreview(normalized);
    hasQueried.value = true;
  } catch {
    previewResult.value = null;
    hasQueried.value = true;
  }
}

/**
 * 切到「患者分项」且本地尚未装载时补查一次（月窗默认查询不算分项）。
 */
watch(resultTab, (tab) => {
  // 非患者分项或尚未查过合计：不补查
  if (tab !== 'patient' || !hasQueried.value) {
    return;
  }
  // 已有分项或查询中：避免重复打 preview
  if (patientSummaries.value.length > 0 || queryLoading.value) {
    return;
  }
  void handleSearch({ includePatientSummaries: true });
});

/** 「查询」按钮：未手改日期时刷结束时刻到当前再查；已手改则严格按所选区间查 */
function handleQueryClick() {
  refreshQueryEndToNow();
  void handleSearch();
}

// 打开交账明细弹窗（默认全选待交账流水）。
function handleSubmitSettlement() {
  const [dateFrom, dateTo] = queryForm.dateRange;
  if (!dateFrom || !dateTo) {
    ElMessage.warning('请选择日结时间');
    return;
  }
  if (!resolveOrgIdForRequest()) {
    ElMessage.warning('请先选择交账科室');
    return;
  }
  if (hasGapHardBlock.value) {
    // 仍打开弹窗供勾选核对；最终提交由后端漏交 Gate 拒绝并带回文案
    ElMessage.warning(gapHardBlockMessage.value || '存在漏交硬栏，请调整日结时间起点后再提交');
  }
  if ((previewResult.value?.paymentCount ?? 0) <= 0) {
    ElMessage.warning('当前没有可交账流水');
    return;
  }
  if (!previewResult.value?.items?.length) {
    ElMessage.warning('待交账明细为空，请重新查询');
    return;
  }
  handoverDialogVisible.value = true;
}

// 弹窗确认后提交勾选 paymentIds。
async function handleHandoverConfirm(paymentIds: string[]) {
  const [dateFrom, dateTo] = queryForm.dateRange;
  const orgId = resolveOrgIdForRequest();
  if (!dateFrom || !dateTo || !orgId || paymentIds.length === 0) {
    return;
  }
  try {
    const result = await runSubmit({
      dateFrom,
      dateTo,
      ...buildCashierFilterPayload(),
      orgId,
      paymentIds,
    });
    handoverDialogVisible.value = false;
    ElMessage.success(`交账成功，单号 ${result.busNo ?? '—'}`);
    await handleSearch();
  } catch {
    // 错误提示由 useRequest 拦截器处理
  }
}

/** 解析交账历史查询时刻窗（按 submitted_at；非法则回落当天）。 */
function resolveHistorySubmittedRange(): { submittedFrom: string; submittedTo: string } {
  const fallbackFrom = dayjs().startOf('day').format('YYYY-MM-DD HH:mm:ss');
  const fallbackTo = dayjs().format('YYYY-MM-DD HH:mm:ss');
  const range = queryForm.dateRange;
  if (!Array.isArray(range) || !range[0] || !range[1]) {
    return { submittedFrom: fallbackFrom, submittedTo: fallbackTo };
  }
  const from = dayjs(range[0]);
  const to = dayjs(range[1]);
  if (!from.isValid() || !to.isValid() || to.isBefore(from)) {
    return { submittedFrom: fallbackFrom, submittedTo: fallbackTo };
  }
  let submittedTo = to.format('YYYY-MM-DD HH:mm:ss');
  // 历史按交账提交时刻；业务窗止时若早于当前，会把今日已交单筛掉
  if (to.isBefore(dayjs())) {
    submittedTo = fallbackTo;
  }
  return {
    submittedFrom: from.format('YYYY-MM-DD HH:mm:ss'),
    submittedTo,
  };
}

async function openHistoryDialog() {
  historyDialogVisible.value = true;
  historyLoading.value = true;
  try {
    const { submittedFrom, submittedTo } = resolveHistorySubmittedRange();
    const data = await pageOutpatientCashierSettlementHistoryApi({
      submittedFrom,
      submittedTo,
      pageIndex: 0,
      pageSize: 50,
    });
    historyItems.value = data?.items ?? [];
  } catch {
    historyItems.value = [];
  } finally {
    historyLoading.value = false;
  }
}

/** 格式化历史时间展示。 */
function formatHistoryTime(time?: string): string {
  if (!time?.trim()) {
    return '—';
  }
  return formatDateTime(time);
}

/** 历史行药房/科室展示：药房优先。 */
function formatHistoryScope(row: OutpatientCashierSettlementHistoryItemDto): string {
  const locationName = row.locationName?.trim();
  if (locationName) {
    return locationName;
  }
  const orgName = row.orgName?.trim();
  if (orgName) {
    return orgName;
  }
  return '—';
}

/** 历史金额两位小数展示。 */
function formatHistoryAmount(value?: number | string): string {
  if (value === null || value === undefined || value === '') {
    return '—';
  }
  const num = Number(value);
  if (Number.isNaN(num)) {
    return String(value);
  }
  return num.toFixed(2);
}

/** 历史行是否可尝试撤回（状态未知时也展示，由后端校验）。 */
function canWithdrawHistoryRow(row: OutpatientCashierSettlementHistoryItemDto): boolean {
  const status = row.statusEnum?.trim();
  return !status || status === SETTLEMENT_STATUS_SUBMITTED;
}

/** 撤回待审交账历史行。 */
async function handleWithdrawHistory(row: OutpatientCashierSettlementHistoryItemDto) {
  const settlementId = preserveApiIdForRequest(row.settlementId);
  if (!settlementId) {
    return;
  }
  try {
    await ElMessageBox.confirm(`确认撤回交账单 ${row.busNo ?? settlementId}？`, '撤回交账', {
      type: 'warning',
      confirmButtonText: '撤回',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  historyWithdrawLoadingId.value = settlementId;
  try {
    await runWithdraw({ settlementId });
    await openHistoryDialog();
    await handleSearch();
  } finally {
    historyWithdrawLoadingId.value = '';
  }
}

/** 重打历史交账合计原单。 */
async function handleReprintHistory(row: OutpatientCashierSettlementHistoryItemDto) {
  await reprintHistoryVoucher(row, 'summary');
}

/** 重打历史交账患者分项（按交账单挂载窗，不限当日）。 */
async function handleReprintHistoryPatient(row: OutpatientCashierSettlementHistoryItemDto) {
  await reprintHistoryVoucher(row, 'patient');
}

/**
 * 历史交账单重打：合计或患者分项；现算挂载 payment，时间窗取交账头 dateFrom/dateTo。
 *
 * @param row 历史行
 * @param mode summary=日结合计；patient=患者分项
 */
async function reprintHistoryVoucher(
  row: OutpatientCashierSettlementHistoryItemDto,
  mode: 'patient' | 'summary',
) {
  const settlementId = preserveApiIdForRequest(row.settlementId);
  if (!settlementId) {
    return;
  }
  historyReprintLoadingId.value = settlementId;
  try {
    const voucher = await loadOutpatientCashierSettlementVoucherApi(settlementId);
    const mountedVoucher = voucher.mountedVoucher;
    // 患者分项：用挂载现算的 patientSummaries，跟交账当时时间窗
    if (mode === 'patient') {
      const patients = mountedVoucher?.patientSummaries ?? [];
      if (!patients.length) {
        ElMessage.info('该交账单暂无患者分项可重打');
        return;
      }
      await printDailySettlement({
        jobName: `门诊交账患者分项-${voucher.busNo ?? settlementId}`,
        bizRef: {
          settlementId,
          busNo: String(voucher.busNo ?? '').trim() || undefined,
          printMode: 'patient',
        },
        source: {
          hospitalName: '',
          documentTitle: '门诊收费日结单（患者分项）',
          cashierName: mountedVoucher?.cashierName ?? '',
          settlementPeriodText: mountedVoucher?.settlementPeriodText ?? '',
          summary: mountedVoucher?.summary as DailySettlementSummaryDto | undefined,
          patientSummaries: patients,
          printMode: 'patient',
          discountFeatureEnabled: Boolean(pageInit.value?.discountFeatureEnabled),
        },
      });
      return;
    }
    if (!mountedVoucher?.summary) {
      ElMessage.info('凭证汇总不可用，明细需按当时挂载 payment 流水现算');
      return;
    }
    await printDailySettlement({
      jobName: `门诊交账原单-${voucher.busNo ?? settlementId}`,
      bizRef: {
        settlementId,
        busNo: String(voucher.busNo ?? '').trim() || undefined,
      },
      source: {
        hospitalName: '',
        documentTitle: '门诊收费日结单',
        cashierName: mountedVoucher.cashierName ?? '',
        settlementPeriodText: mountedVoucher.settlementPeriodText ?? '',
        rows: mountedVoucher.rows as DailySettlementChannelRowDto[] | undefined,
        summary: mountedVoucher.summary as DailySettlementSummaryDto,
        printMode: 'summary',
        discountFeatureEnabled: Boolean(pageInit.value?.discountFeatureEnabled),
      },
    });
  } catch {
    ElMessage.info('加载凭证失败，明细需按当时挂载 payment 流水现算');
  } finally {
    historyReprintLoadingId.value = '';
  }
}

/**
 * 按所选日结时间窗拼导出文件名（禁止只用「此刻」时间戳冒充当日）。
 *
 * @param prefix 文件名前缀
 * @param dateFrom 窗起
 * @param dateTo 窗止
 */
function buildDailySettlementExportFileName(
  prefix: string,
  dateFrom?: string,
  dateTo?: string,
): string {
  const fromStamp = String(dateFrom ?? '')
    .trim()
    .replace(/[-:\s]/g, '')
    .slice(0, 14);
  const toStamp = String(dateTo ?? '')
    .trim()
    .replace(/[-:\s]/g, '')
    .slice(0, 14);
  // 缺窗时回落前缀，避免空文件名
  if (!fromStamp || !toStamp) {
    return `${prefix}.xlsx`;
  }
  return `${prefix}_${fromStamp}_${toStamp}.xlsx`;
}

/**
 * 导出日结合计 Excel（后端 POI 真 xlsx；四列网格版式；与页面所选 dateFrom/dateTo 同筛）。
 */
async function handleExportSettlement() {
  if (!hasQueried.value || (!hasFinTypeDisplay.value && !hasSummaryDisplay.value)) {
    ElMessage.warning('请先查询日结汇总后再导出');
    return;
  }
  // 进行中忽略连点
  if (exportSettlementLoading.value) {
    return;
  }
  // 严格用当前表单时间窗，选什么时候就导什么时候
  const body = buildPreviewRequest();
  if (!body.orgId) {
    ElMessage.warning('请先选择交账科室');
    return;
  }
  exportSettlementLoading.value = true;
  try {
    const data = await exportOutpatientDailySettlementSummaryApi(body);
    const fileName = buildDailySettlementExportFileName(
      '门诊收费日结单',
      body.dateFrom,
      body.dateTo,
    );
    downloadBinaryExportFile({ ...data, fileName }, fileName);
    ElMessage.success('导出成功');
  } catch {
    ElMessage.error('导出失败，请稍后重试');
  } finally {
    exportSettlementLoading.value = false;
  }
}

/**
 * 导出患者分项 Excel（后端同筛重算；不依赖当前 Tab 是否已装分项；跟所选时间窗）。
 */
async function handleExportPatientSummaries() {
  // 未查询则拒导（后端强制装配患者分项，不依赖当前 Tab 是否已加载）
  if (!hasQueried.value) {
    ElMessage.warning('请先查询日结汇总后再导出');
    return;
  }
  // 进行中忽略连点
  if (exportPatientLoading.value) {
    return;
  }
  // 强制 includePatientSummaries，按所选窗重算
  const body = buildPreviewRequest(true);
  if (!body.orgId) {
    ElMessage.warning('请先选择交账科室');
    return;
  }
  exportPatientLoading.value = true;
  try {
    const data = await exportOutpatientDailySettlementPatientSummariesApi(body);
    const fileName = buildDailySettlementExportFileName(
      '门诊日结患者分项',
      body.dateFrom,
      body.dateTo,
    );
    downloadBinaryExportFile({ ...data, fileName }, fileName);
    ElMessage.success(`导出成功，共 ${data.rowCount ?? 0} 行`);
  } catch {
    ElMessage.error('导出失败，请稍后重试');
  } finally {
    exportPatientLoading.value = false;
  }
}

/** 打印当前 Tab：合计单或患者分项单（互不影响交账）。 */
async function handlePrintSettlement() {
  if (resultTab.value === 'patient') {
    await handlePrintPatientSettlement();
    return;
  }
  if (!previewResult.value?.summary) {
    ElMessage.warning('请先查询日结汇总后再打印');
    return;
  }
  printSubmitting.value = true;
  try {
    const [dateFrom, dateTo] = queryForm.dateRange;
    await printDailySettlement({
      jobName: '门诊收费日结单',
      bizRef: {
        orgId: resolveOrgIdForRequest() ?? '',
        dateFrom: dateFrom ?? '',
        dateTo: dateTo ?? '',
        cashierIds: queryForm.cashierIds
          .filter((id) => id !== FILTER_ALL_VALUE)
          .map((id) => preserveApiIdForRequest(id))
          .filter((id): id is string => Boolean(id)),
      },
      source: {
        hospitalName: '',
        documentTitle: '门诊收费日结单',
        cashierName: selectedCashierLabel.value === '—' ? '' : selectedCashierLabel.value,
        settlementPeriodText: headerDateRangeText.value === '—' ? '' : headerDateRangeText.value,
        rows: previewResult.value.rows,
        summary: resolvedSummary.value,
        printMode: 'summary',
        discountFeatureEnabled: Boolean(pageInit.value?.discountFeatureEnabled),
      },
    });
  } finally {
    printSubmitting.value = false;
  }
}

/** 打印患者分项日结单（与合计同源、单独一单；不含预交金）。 */
async function handlePrintPatientSettlement() {
  // 月窗默认未装分项：打印前补查一次
  if (!patientSummaries.value.length) {
    await handleSearch({ includePatientSummaries: true });
  }
  if (!patientSummaries.value.length) {
    ElMessage.warning('暂无患者分项可打印');
    return;
  }
  printSubmitting.value = true;
  try {
    const [dateFrom, dateTo] = queryForm.dateRange;
    await printDailySettlement({
      jobName: '门诊收费日结单（患者分项）',
      bizRef: {
        orgId: resolveOrgIdForRequest() ?? '',
        dateFrom: dateFrom ?? '',
        dateTo: dateTo ?? '',
        cashierIds: queryForm.cashierIds
          .filter((id) => id !== FILTER_ALL_VALUE)
          .map((id) => preserveApiIdForRequest(id))
          .filter((id): id is string => Boolean(id)),
        printMode: 'patient',
      },
      source: {
        hospitalName: '',
        documentTitle: '门诊收费日结单（患者分项）',
        cashierName: selectedCashierLabel.value === '—' ? '' : selectedCashierLabel.value,
        settlementPeriodText: headerDateRangeText.value === '—' ? '' : headerDateRangeText.value,
        summary: previewResult.value?.summary,
        patientSummaries: patientSummaries.value,
        printMode: 'patient',
        discountFeatureEnabled: Boolean(pageInit.value?.discountFeatureEnabled),
      },
    });
  } finally {
    printSubmitting.value = false;
  }
}

onMounted(async () => {
  try {
    await loadPageInit();
    if (resolveOrgIdForRequest()) {
      await handleSearch();
    }
  } catch {
    // init 失败时不自动查询
  } finally {
    pageReady.value = true;
  }
});

/**
 * keep-alive 再次进入：仅默认「进行中当天窗」把截止刷到当前；
 * 用户已手选时间窗（含历史日）必须原样保留，导出/打印严格跟所选起止。
 */
onActivated(() => {
  if (!pageReady.value) {
    return;
  }
  // 手选过时间窗时禁止清标志、禁止把截止刷成现在（否则历史窗被扩成「昨日起～此刻」）
  if (!dateRangeManuallyEdited.value) {
    refreshQueryEndToNow();
  }
  if (!resolveOrgIdForRequest()) {
    return;
  }
  void handleSearch();
});
</script>

<template>
  <Page
    auto-content-height
    class="daily-settlement-page min-h-0 bg-[var(--el-fill-color-light)] p-2"
    content-class="!flex !h-full !min-h-0 !min-w-0 !flex-col !overflow-hidden !p-0"
  >
    <div
      class="daily-settlement-layout flex h-full min-h-0 min-w-0 w-[70%] max-w-[70%] shrink-0 flex-col gap-2 self-start overflow-hidden"
    >
      <ElCard shadow="never" class="daily-settlement-query-card shrink-0">
        <ElForm
          :inline="true"
          :model="queryForm"
          class="daily-settlement-query-form flex flex-nowrap items-center overflow-x-auto"
        >
          <ElFormItem label="日结时间">
            <ElDatePicker
              v-model="queryForm.dateRange"
              type="datetimerange"
              unlink-panels
              value-format="YYYY-MM-DD HH:mm:ss"
              format="YYYY-MM-DD HH:mm:ss"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              :clearable="false"
              class="!w-[400px]"
              :shortcuts="dateTimeRangeShortcuts"
              @change="handleDateRangeChange"
            />
          </ElFormItem>
          <ElFormItem label="费用性质">
            <ElSelect
              v-model="queryForm.expenseProperty"
              placeholder="请选择费用性质"
              class="!w-[140px]"
              filterable
              @change="handleSearch"
            >
              <ElOption
                v-for="item in expensePropertyOptions"
                :key="`expense-${item.value}`"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem label="款员">
            <ElSelect
              v-model="queryForm.cashierIds"
              multiple
              clearable
              placeholder="不选=全部"
              class="!w-auto !min-w-[220px]"
              filterable
              @change="handleCashierIdsChange"
            >
              <ElOption
                v-for="item in cashierOptions"
                :key="`cashier-${item.value}`"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </ElFormItem>
          <div class="ml-auto flex shrink-0 items-center gap-2">
            <ElButton
              type="primary"
              :loading="queryLoading || initLoading"
              @click="handleQueryClick"
            >
              查询
            </ElButton>
            <ElButton plain :loading="historyLoading" @click="openHistoryDialog">
              交账历史
            </ElButton>
            <ElButton
              plain
              :loading="printSubmitting"
              :disabled="!canPrintSettlement"
              @click="handlePrintSettlement"
            >
              {{ resultTab === 'patient' ? '打印患者分项' : '打印日结单' }}
            </ElButton>
            <ElButton
              plain
              :loading="exportSettlementLoading"
              :disabled="!hasQueried || (!hasFinTypeDisplay && !hasSummaryDisplay)"
              @click="handleExportSettlement"
            >
              导出日结单
            </ElButton>
            <ElButton
              plain
              :loading="exportPatientLoading"
              :disabled="!canExportPatientSummaries"
              @click="handleExportPatientSummaries"
            >
              导出患者分项
            </ElButton>
            <ElButton
              type="primary"
              plain
              :loading="submitLoading"
              :disabled="!canSubmitSettlement"
              @click="handleSubmitSettlement"
            >
              确认交账
            </ElButton>
          </div>
        </ElForm>
      </ElCard>

      <ElCard shadow="never" class="daily-settlement-card min-h-0 flex-1 overflow-hidden">
        <div class="flex h-full min-h-0 flex-col gap-2.5 overflow-y-auto">
          <h3
            class="text-center text-lg font-semibold leading-tight tracking-wide text-[var(--el-text-color-primary)]"
          >
            门诊收费日结单
          </h3>

          <ElAlert
            v-if="hasQueried && hasGapHardBlock"
            type="error"
            :closable="false"
            show-icon
            class="daily-settlement-alert"
            :title="gapHardBlockMessage"
          />
          <ElAlert
            v-if="hasQueried && gapSoftWarnCount > 0"
            type="warning"
            :closable="false"
            show-icon
            class="daily-settlement-alert"
            :title="`截止后仍有 ${gapSoftWarnCount} 笔未交账（仅提醒，不拦截提交）`"
          />

          <div
            class="grid grid-cols-4 gap-x-4 gap-y-1 border-b border-[var(--el-border-color)] pb-2.5 text-sm leading-snug"
          >
            <div>
              <span class="text-[var(--el-text-color-regular)]">款员：</span>
              {{ selectedCashierLabel }}
            </div>
            <div>
              <ElTooltip
                content="按 payment 流水条数计，含 0 元收费与一收一退抵净流水，须归档后才会从待交账列表消失"
                placement="top"
              >
                <span class="cursor-help text-[var(--el-text-color-regular)]"
                  >待交账流水笔数：</span
                >
              </ElTooltip>
              {{ paymentCountText }}
            </div>
            <div class="col-span-2">
              <span class="text-[var(--el-text-color-regular)]">时间：</span>
              {{ headerDateRangeText }}
            </div>
          </div>

          <template v-if="hasQueried">
            <ElTabs v-model="resultTab" class="daily-settlement-result-tabs mt-1 shrink-0">
              <ElTabPane label="日结合计" name="summary">
                <template v-if="hasFinTypeDisplay">
                  <div
                    class="flex flex-col gap-1.5 border-b border-[var(--el-border-color)] pb-2.5"
                  >
                    <div
                      v-for="(row, rowIndex) in channelSummaryColumns"
                      :key="`fin-type-${rowIndex}`"
                      class="grid grid-cols-4 gap-x-5 gap-y-1 text-sm leading-snug"
                    >
                      <div
                        v-for="item in row"
                        :key="item.label"
                        class="flex justify-between gap-2 text-[var(--el-text-color-primary)]"
                      >
                        <span class="text-[var(--el-text-color-regular)]">{{ item.label }}：</span>
                        <span class="font-medium">{{ item.value }}</span>
                      </div>
                    </div>
                  </div>
                </template>

                <template v-if="hasSummaryDisplay">
                  <DailySettlementSummaryPanel
                    :summary="resolvedSummary"
                    :discount-feature-enabled="Boolean(pageInit?.discountFeatureEnabled)"
                  />
                </template>

                <ElEmpty
                  v-if="!queryLoading && !hasFinTypeDisplay && !hasSummaryDisplay"
                  description="当前日结时间范围内暂无收费汇总"
                  class="py-6"
                />
              </ElTabPane>

              <ElTabPane label="患者分项" name="patient">
                <div v-if="hasPatientSummaryDisplay" class="flex flex-col gap-3 pb-4 pr-1">
                  <div
                    v-for="block in patientSummaries"
                    :key="`patient-${block.seqNo}-${block.paymentBusNo ?? block.encounterId ?? block.patientId ?? ''}`"
                    class="overflow-hidden rounded-lg border border-solid border-[var(--el-border-color)] bg-[var(--el-bg-color)]"
                  >
                    <div
                      class="border-b border-solid border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-light)] px-3 py-2 text-sm font-medium text-[var(--el-text-color-primary)]"
                    >
                      {{ formatPatientBlockTitle(block) }}
                    </div>
                    <div class="px-3 py-3">
                      <DailySettlementSummaryPanel
                        :summary="block.summary"
                        omit-retail-upload-diff
                        :discount-feature-enabled="Boolean(pageInit?.discountFeatureEnabled)"
                      />
                    </div>
                  </div>
                </div>
                <ElEmpty
                  v-else-if="!queryLoading"
                  description="当前日结时间范围内暂无患者分项"
                  class="py-6"
                />
              </ElTabPane>
            </ElTabs>
          </template>

          <ElEmpty
            v-if="!hasQueried && !queryLoading"
            description="请选择日结时间后查询"
            class="py-6"
          />
        </div>
      </ElCard>
    </div>

    <DailySettlementHandoverDialog
      v-model:visible="handoverDialogVisible"
      :items="previewResult?.items ?? []"
      :handover-rows="previewResult?.handoverRows"
      :handover-summary="previewResult?.handoverSummary"
      :zero-net-income-hint="isZeroNetIncome"
      :loading="submitLoading"
      @confirm="handleHandoverConfirm"
    />

    <ElDialog
      v-model="historyDialogVisible"
      title="交账历史（重打原单）"
      width="92%"
      top="4vh"
      destroy-on-close
      class="daily-settlement-history-dialog"
    >
      <ElTable v-loading="historyLoading" :data="historyItems" border stripe height="560">
        <ElTableColumn
          prop="busNo"
          label="交账单号"
          min-width="170"
          align="center"
          show-overflow-tooltip
        />
        <ElTableColumn label="科室" min-width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ formatHistoryScope(row) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="业务窗" min-width="300" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ formatHistoryTime(row.dateFrom) }} ~ {{ formatHistoryTime(row.dateTo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="submitterName" label="交账人" width="100" align="center">
          <template #default="{ row }">
            {{ row.submitterName?.trim() || '—' }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="交账时间" width="170" align="center">
          <template #default="{ row }">
            {{ formatHistoryTime(row.submittedAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="approverName" label="审批人" width="100" align="center">
          <template #default="{ row }">
            {{ row.approverName?.trim() || '—' }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="审批时间" width="170" align="center">
          <template #default="{ row }">
            {{ formatHistoryTime(row.approvedAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="paymentCount"
          label="笔数"
          width="80"
          align="right"
          header-align="right"
        />
        <ElTableColumn label="金额" width="110" align="right" header-align="right">
          <template #default="{ row }">
            {{ formatHistoryAmount(row.totalIncome) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusEnumText" label="状态" width="100" align="center" />
        <ElTableColumn label="操作" width="260" fixed="right" align="center">
          <template #default="{ row }">
            <ElButton
              link
              type="primary"
              :loading="historyReprintLoadingId === String(row.settlementId ?? '')"
              @click="handleReprintHistory(row)"
            >
              重打原单
            </ElButton>
            <ElButton
              link
              type="primary"
              :loading="historyReprintLoadingId === String(row.settlementId ?? '')"
              @click="handleReprintHistoryPatient(row)"
            >
              重打患者分项
            </ElButton>
            <ElButton
              v-if="canWithdrawHistoryRow(row)"
              link
              type="warning"
              :loading="
                historyWithdrawLoadingId === String(row.settlementId ?? '') || withdrawLoading
              "
              @click="handleWithdrawHistory(row)"
            >
              撤回
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </ElDialog>
  </Page>
</template>

<style scoped>
.daily-settlement-query-card :deep(.el-card__body) {
  padding: 10px 14px;
}

.daily-settlement-card :deep(.el-card__body) {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  padding: 10px 14px;
  overflow: hidden;
}

.daily-settlement-query-form :deep(.el-form-item) {
  margin-right: 12px;
  margin-bottom: 0;
}

.daily-settlement-alert {
  --el-alert-padding: 8px 12px;
}

.daily-settlement-alert :deep(.el-alert__title) {
  font-size: 13px;
  line-height: 1.35;
}

.daily-settlement-history-dialog :deep(.el-dialog__body) {
  padding-top: 8px;
}
</style>
