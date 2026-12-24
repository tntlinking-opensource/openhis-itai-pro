<script lang="ts" setup>
/**
 * 诊疗目录列表（L2）：L2ListShell + L2QueryBar，弹窗编辑与导入导出。
 */
import type { ServiceCatalogInitResponse, ServiceCatalogItem } from '#/api';
import type { ServiceCatalogImportProgressResult } from '#/api';

import { computed, nextTick, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

import {
  ElButton,
  ElDialog,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElProgress,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  deleteServiceCatalogApi,
  downloadServiceCatalogImportErrorFileApi,
  downloadServiceCatalogImportTemplateApi,
  exportServiceCatalogApi,
  getImportServiceCatalogProgressApi,
  getServiceCatalogApi,
  pageServiceCatalogApi,
  serviceCatalogInitApi,
  startImportServiceCatalogApi,
  startServiceCatalogApi,
  stopServiceCatalogApi,
} from '#/api';
import StatusEnumTag from '#/components/status-enum-tag.vue';
import {
  BUILT_IN_ACTIVITY_EDIT_HINT,
  isBuiltInActivity,
} from '#/constants/domain/built-in-activity-definition';
import { PublicationStatusCode } from '#/constants/domain/publication-status';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { SERVICE_CATALOG_EXPORT_COLUMNS } from '#/utils/export/catalog-excel-export-columns';
import { downloadBinaryExportFile } from '#/utils/export/download-binary-export';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import { resolveCatalogRecordNavigation } from '#/views/basic/catalog/catalog-record-nav';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import BuiltInBusNoRebindDialog from './built-in-bus-no-rebind-dialog.vue';
import EditDialog from './edit-dialog.vue';

defineOptions({ name: 'BasicServiceCatalogIndex' });

const route = useRoute();
const router = useRouter();

interface SelectOption {
  label: string;
  value: string;
}

const queryParams = ref({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  /** 目录分类筛选；空字符串表示「全部」 */
  categoryCode: '',
  /** 业务类型筛选；空字符串表示「全部」 */
  typeEnum: '',
  /** 启用状态；空字符串表示「全部」 */
  statusEnum: '' as string,
  /** 绑定子项；空字符串表示「全部」；'true'/'false' 提交时转 Boolean */
  childrenFlag: '' as string,
  /** 医保对码；空字符串表示「全部」；'true'/'false' 传布尔 */
  ybMatchFlag: '' as string,
  /** 医保编码模糊；空表示不限 */
  ybNo: '' as string,
});

const tableData = ref<ServiceCatalogItem[]>([]);
const loading = ref(false);
const total = ref(0);
const selectedRows = ref<ServiceCatalogItem[]>([]);
const tableRef = ref<InstanceType<typeof ElTable> | null>(null);

const editDialogVisible = ref(false);
/** 换编码（内置皮试/代煎/采血费）弹窗 */
const rebindDialogVisible = ref(false);
const editFormData = ref<Partial<ServiceCatalogItem>>({});
const catalogNavLoading = ref(false);
const initOptions = ref<ServiceCatalogInitResponse>({} as ServiceCatalogInitResponse);

const importFileInputRef = ref<HTMLInputElement | null>(null);
const importLoading = ref(false);
const exportLoading = ref(false);
const importProgressVisible = ref(false);
const importProgress = ref<ServiceCatalogImportProgressResult | null>(null);

const PROGRESS_POLL_INTERVAL_MS = 500;

const statusOptions: SelectOption[] = [
  { label: '全部', value: '' },
  { label: '已启用', value: PublicationStatusCode.ACTIVE },
  { label: '已停用', value: PublicationStatusCode.INACTIVE },
];

const childrenFlagOptions: SelectOption[] = [
  { label: '全部', value: '' },
  { label: '是', value: 'true' },
  { label: '否', value: 'false' },
];

const ybMatchOptions: SelectOption[] = [
  { label: '全部', value: '' },
  { label: '已对码', value: 'true' },
  { label: '未对码', value: 'false' },
];

/** 当前页诊疗 id，供编辑弹窗上下翻 */
const catalogNavIds = computed(() =>
  tableData.value.map((row) => String(row.id ?? '').trim()).filter(Boolean),
);

const importProgressPercent = computed(() => {
  const p = importProgress.value?.percent;
  if (typeof p === 'number' && Number.isFinite(p)) {
    return Math.min(100, Math.max(0, p));
  }
  return 0;
});

const importProgressText = computed(() => {
  const p = importProgress.value;
  if (!p) {
    return '';
  }
  if (p.message) {
    return p.message;
  }
  return `${p.processed ?? 0}/${p.total ?? 0}`;
});

const importProgressBarStatus = computed(() => {
  const status = importProgress.value?.status;
  if (status === 'SUCCEEDED') {
    return 'success';
  }
  if (status === 'FAILED') {
    return 'exception';
  }
  return undefined;
});

/** 将 init 接口分类选项转为下拉框格式 */
function convertCategoryOptions(options: unknown): Array<{ label: string; value: string }> {
  if (!options || !Array.isArray(options)) {
    return [];
  }
  return options
    .filter(
      (item): item is { label: string; value: number | string } =>
        typeof item === 'object' &&
        item !== null &&
        'label' in item &&
        'value' in item &&
        (typeof item.value === 'string' || typeof item.value === 'number'),
    )
    .map((item) => ({
      label: item.label,
      value: String(item.value),
    }));
}

const categoryCodeOptions = computed(() =>
  convertCategoryOptions(initOptions.value?.diagnosisCategoryOptions),
);

/** 业务类型下拉（init.typeEnumOptions） */
const typeEnumOptions = computed(() =>
  convertCategoryOptions(initOptions.value?.typeEnumOptions),
);

/** 列表「是否对码」：仅 true/1 视为已对码，空与 false 均为否。 */
function formatYbMatchedText(flag: unknown): string {
  if (flag === true || flag === 1 || flag === '1') {
    return '是';
  }
  if (typeof flag === 'string' && flag.trim().toLowerCase() === 'true') {
    return '是';
  }
  return '否';
}

/** 列表创建时间。 */
function formatCreatedAt(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '--';
  }
  return formatDateTime(value as string) || '--';
}

/** 列表售价展示。 */
function formatRetailPrice(price: unknown): string {
  if (price === null || price === undefined || price === '') {
    return '--';
  }
  const num = Number(price);
  return Number.isFinite(num) ? formatMoneyDisplay(num) : String(price);
}

/**
 * 列表/详情 `childrenFlag` 是否为「已绑定子项」
 *（列表 Boolean；详情 0/1；兼容字符串 true/1）。
 */
function isChildrenBound(flag: unknown): boolean {
  if (flag === true || flag === 1 || flag === '1') {
    return true;
  }
  if (typeof flag === 'string' && flag.trim().toLowerCase() === 'true') {
    return true;
  }
  return false;
}

/** 列表行是否为产品内置诊疗（禁止删/停用；按 busNo / 嘱托名） */
function isBuiltInServiceRow(row: ServiceCatalogItem | null | undefined): boolean {
  return isBuiltInActivity(row?.busNo, row?.name);
}

/** 是否已启用（兼容字符串编码与历史数值 2） */
function isServicePublicationActive(row: ServiceCatalogItem): boolean {
  const status = row.statusEnum;
  return (
    status === PublicationStatusCode.ACTIVE ||
    status === 2 ||
    status === '2' ||
    status === 1 ||
    status === '1'
  );
}

/** 是否已停用（兼容字符串编码与历史数值 3） */
function isServicePublicationRetired(row: ServiceCatalogItem): boolean {
  const status = row.statusEnum;
  return (
    status === PublicationStatusCode.INACTIVE ||
    status === 3 ||
    status === '3'
  );
}

/** 分类/业务类型筛选归一：空/数组转可提交的 string（对齐耗材目录） */
function normalizeCategoryCodeForApi(raw: unknown): string | undefined {
  if (raw === undefined || raw === null) {
    return undefined;
  }
  if (Array.isArray(raw)) {
    if (raw.length === 0) {
      return undefined;
    }
    const first = String(raw[0] ?? '').trim();
    return first === '' ? undefined : first;
  }
  const s = String(raw).trim();
  return s === '' ? undefined : s;
}

/** 业务类型筛选归一：复用分类码归一（空 → undefined） */
function normalizeTypeEnumForApi(raw: unknown): string | undefined {
  return normalizeCategoryCodeForApi(raw);
}

/** 发布状态筛选归一：空/全部 → undefined */
function normalizeStatusEnumForApi(raw: unknown): string | undefined {
  if (raw === undefined || raw === null) {
    return undefined;
  }
  const s = String(raw).trim();
  return s === '' ? undefined : s;
}

/** 绑定子项筛选归一：空 → undefined；'true'/'false'/布尔 → boolean */
function normalizeChildrenFlagForApi(raw: unknown): boolean | undefined {
  if (raw === undefined || raw === null || raw === '') {
    return undefined;
  }
  if (raw === true || raw === 1 || raw === '1' || raw === 'true') {
    return true;
  }
  if (raw === false || raw === 0 || raw === '0' || raw === 'false') {
    return false;
  }
  return undefined;
}

/** 医保对码筛选归一：空/全部 → undefined；true/false 字符串 → boolean */
function normalizeYbMatchFlagForApi(raw: unknown): boolean | undefined {
  if (raw === undefined || raw === null) {
    return undefined;
  }
  if (typeof raw === 'boolean') {
    return raw;
  }
  const s = String(raw).trim().toLowerCase();
  if (s === '' || s === '全部') {
    return undefined;
  }
  if (s === 'true' || s === '1') {
    return true;
  }
  if (s === 'false' || s === '0') {
    return false;
  }
  return undefined;
}

/** 医保编码筛选归一：空 → undefined */
function normalizeYbNoForApi(raw: unknown): string | undefined {
  if (raw === undefined || raw === null) {
    return undefined;
  }
  const s = String(raw).trim();
  return s === '' ? undefined : s;
}

/** 序号（跨页连续） */
function rowIndexMethod(index: number): number {
  return (queryParams.value.pageNo - 1) * queryParams.value.pageSize + index + 1;
}

/** 延时工具 */
function sleep(ms: number) {
  return new Promise<void>((resolve) => {
    setTimeout(resolve, ms);
  });
}

/** 是否为 429 限流错误 */
function isTooManyRequestsError(error: unknown): boolean {
  const err = error as { response?: { status?: number }; status?: number };
  return err?.response?.status === 429 || err?.status === 429;
}

/** File → 纯 base64 */
function readFileAsBase64(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.addEventListener('load', () => {
      const result = String(reader.result ?? '');
      const comma = result.indexOf(',');
      if (comma >= 0) {
        resolve(result.slice(comma + 1));
        return;
      }
      resolve(result);
    });
    reader.addEventListener('error', () => reject(reader.error ?? new Error('读取文件失败')));
    reader.readAsDataURL(file);
  });
}

/** 清空表格勾选 */
async function clearTableSelection() {
  selectedRows.value = [];
  await nextTick();
  tableRef.value?.clearSelection();
}

/**
 * 打开换编码：绑定皮试/代煎/采血费写死业务身份到目录项。
 */
function handleOpenRebindDialog() {
  rebindDialogVisible.value = true;
}

/** 换编码成功后刷新列表 */
async function handleRebindSuccess() {
  await handleQuery();
}

/** 拉取列表 */
async function handleQuery() {
  loading.value = true;
  try {
    const response = await pageServiceCatalogApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      keyword: queryParams.value.keyword || undefined,
      categoryCode: normalizeCategoryCodeForApi(queryParams.value.categoryCode),
      typeEnum: normalizeTypeEnumForApi(queryParams.value.typeEnum),
      statusEnum: normalizeStatusEnumForApi(queryParams.value.statusEnum),
      childrenFlag: normalizeChildrenFlagForApi(queryParams.value.childrenFlag),
      ybMatchFlag: normalizeYbMatchFlagForApi(queryParams.value.ybMatchFlag),
      ybNo: normalizeYbNoForApi(queryParams.value.ybNo),
      // 目录维护须见明细子项（组套选品等默认隐藏）
      includeReferencedPackageChildren: true,
    });

    const parsed = parsePagedRowsFromApiData<ServiceCatalogItem>(response.data);
    tableData.value = parsed.content;
    total.value = parsed.totalCount;
  } catch (error) {
    console.error('查询失败:', error);
    ElMessage.error('查询失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 搜索：回第一页再查 */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void handleQuery();
}

/** 重置条件并查询 */
function handleReset() {
  const pageSize = queryParams.value.pageSize;
  queryParams.value = {
    pageNo: 1,
    pageSize,
    keyword: '',
    categoryCode: '',
    typeEnum: '',
    statusEnum: '',
    childrenFlag: '',
    ybMatchFlag: '',
    ybNo: '',
  };
  void handleQuery();
}

/** 下拉 change 即搜 */
function handleFilterChange() {
  queryParams.value.pageNo = 1;
  void handleQuery();
}

/** 关键词回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 分页变更 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void handleQuery();
}

/** 表格勾选变更 */
function handleSelectionChange(rows: ServiceCatalogItem[]) {
  selectedRows.value = rows;
}

/**
 * 打开新增：先重拉 init（含 activity_type_code），避免字典增码后仍用进页缓存。
 */
async function handleAdd() {
  await loadInitOptions();
  editFormData.value = {};
  editDialogVisible.value = true;
}

/**
 * 打开编辑：先重拉 init，保证业务类型下拉与术语字典一致。
 */
async function handleEdit(row: ServiceCatalogItem) {
  await loadInitOptions();
  editFormData.value = { ...row };
  editDialogVisible.value = true;
}

/** 弹窗内按列表顺序切换到指定诊疗 */
function openServiceEditorById(id: string) {
  const row = tableData.value.find((item) => String(item.id ?? '') === id);
  if (!row) {
    ElMessage.warning('未找到对应记录');
    return;
  }
  editFormData.value = { ...row };
  editDialogVisible.value = true;
}

/** 弹窗上一个/下一个：同页切记录，边界则翻页后再开相邻记录 */
async function handleNavigateRecord(direction: -1 | 1) {
  const plan = resolveCatalogRecordNavigation({
    recordIds: catalogNavIds.value,
    currentId: editFormData.value?.id,
    direction,
    pageNo: queryParams.value.pageNo,
    pageSize: queryParams.value.pageSize,
    listTotal: total.value,
  });
  if (plan.kind === 'none') {
    return;
  }
  if (plan.kind === 'same-page') {
    openServiceEditorById(plan.id);
    return;
  }
  catalogNavLoading.value = true;
  try {
    queryParams.value.pageNo = plan.targetPageNo;
    await handleQuery();
    const ids = catalogNavIds.value;
    const targetId = plan.pick === 'first' ? ids[0] : ids[ids.length - 1];
    if (!targetId) {
      ElMessage.warning(direction === 1 ? '下一页没有可编辑记录' : '上一页没有可编辑记录');
      return;
    }
    openServiceEditorById(targetId);
  } finally {
    catalogNavLoading.value = false;
  }
}

/** 编辑弹窗保存成功后刷新列表 */
function handleEditSuccess() {
  editFormData.value = {};
  void handleQuery();
}

/** 拉取 init 下拉选项 */
async function loadInitOptions() {
  try {
    const response = await serviceCatalogInitApi();
    const data: ServiceCatalogInitResponse = response.data || ({} as ServiceCatalogInitResponse);
    if (data) {
      initOptions.value = data;
    }
  } catch (error) {
    console.error('获取初始化选项失败:', error);
    ElMessage.error('获取初始化选项失败，请稍后重试');
  }
}

/** 下载诊疗目录导入模板 */
async function handleDownloadImportTemplate() {
  try {
    const data = await downloadServiceCatalogImportTemplateApi();
    if (!data?.fileBytes?.trim()) {
      ElMessage.warning('模板内容为空，请稍后重试');
      return;
    }
    downloadBinaryExportFile(data, data.fileName ?? '诊疗目录导入模板_v1.0.xlsx');
    ElMessage.success('模板已下载');
  } catch (error) {
    console.error('下载导入模板失败:', error);
    ElMessage.error('下载导入模板失败，请稍后重试');
  }
}

/**
 * 按当前筛选导出诊疗目录（与导入模板同列；超上限时后端 truncated）
 */
async function handleExportCatalog() {
  exportLoading.value = true;
  try {
    const result = await exportServiceCatalogApi({
      keyword: queryParams.value.keyword || undefined,
      categoryCode: queryParams.value.categoryCode || undefined,
      typeEnum: normalizeTypeEnumForApi(queryParams.value.typeEnum),
      statusEnum: normalizeStatusEnumForApi(queryParams.value.statusEnum),
      childrenFlag: normalizeChildrenFlagForApi(queryParams.value.childrenFlag),
      ybMatchFlag: normalizeYbMatchFlagForApi(queryParams.value.ybMatchFlag),
      ybNo: normalizeYbNoForApi(queryParams.value.ybNo),
      exportColumns: SERVICE_CATALOG_EXPORT_COLUMNS,
    });
    if (!result?.fileBytes?.trim()) {
      ElMessage.warning('导出内容为空');
      return;
    }
    downloadBinaryExportFile(result, result.fileName ?? '诊疗目录导出.xlsx');
    if (result.truncated) {
      ElMessage.warning(
        `已导出 ${result.exportedRowCount ?? 0} 条（已达上限，结果已截断，请缩小筛选后再导）`,
      );
      return;
    }
    ElMessage.success(`已导出 ${result.exportedRowCount ?? 0} 条`);
  } catch (error) {
    console.error('导出诊疗目录失败:', error);
    ElMessage.error('导出失败，请稍后重试');
  } finally {
    exportLoading.value = false;
  }
}

/** 触发隐藏 file 选择导入文件 */
function handleImportClick() {
  importFileInputRef.value?.click();
}

/** 轮询导入进度直至成功或失败 */
async function pollImportUntilSettled(jobId: string): Promise<ServiceCatalogImportProgressResult> {
  const maxRounds = 3600;
  for (let i = 0; i < maxRounds; i += 1) {
    try {
      const progress = await getImportServiceCatalogProgressApi(jobId);
      importProgress.value = progress;
      const status = progress.status || '';
      if (status === 'SUCCEEDED' || status === 'FAILED') {
        return progress;
      }
    } catch (error) {
      if (isTooManyRequestsError(error)) {
        await sleep(PROGRESS_POLL_INTERVAL_MS * 2);
        continue;
      }
      throw error;
    }
    await sleep(PROGRESS_POLL_INTERVAL_MS);
  }
  throw new Error('导入超时，请稍后刷新列表确认是否已写入');
}

/** 导入失败：提示并可选下载错误标注表 */
async function handleImportFailure(progress: ServiceCatalogImportProgressResult) {
  const message = progress.message || '导入失败';
  const token = progress.errorFileToken;
  if (token) {
    try {
      await ElMessageBox.confirm(
        `${message}\n可下载带「错误说明」列的原表，修改后整文件重传。`,
        '导入失败',
        {
          confirmButtonText: '下载错误标注表',
          cancelButtonText: '关闭',
          type: 'warning',
        },
      );
      const fileResult = await downloadServiceCatalogImportErrorFileApi(token);
      if (!fileResult?.fileBytes?.trim()) {
        ElMessage.warning('错误标注文件为空或已过期');
        return;
      }
      downloadBinaryExportFile(fileResult, fileResult.fileName ?? '诊疗目录导入_错误标注.xlsx');
    } catch (boxError) {
      if (boxError !== 'cancel') {
        console.error('下载错误标注表失败:', boxError);
      }
    }
    return;
  }
  ElMessage.error(message);
}

/** 选择 xlsx 后上传并轮询导入进度 */
async function handleImportFileChange(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) {
    return;
  }
  const lower = file.name.toLowerCase();
  if (!lower.endsWith('.xlsx')) {
    ElMessage.warning('请选择 .xlsx 格式的导入模板文件');
    return;
  }
  importLoading.value = true;
  importProgressVisible.value = true;
  importProgress.value = { status: 'PENDING', percent: 0, message: '准备上传…' };
  try {
    const fileBytes = await readFileAsBase64(file);
    const started = await startImportServiceCatalogApi({
      fileBytes,
      fileName: file.name,
    });
    const jobId = started.jobId;
    if (!jobId) {
      throw new Error('未返回导入任务 ID');
    }
    const progress = await pollImportUntilSettled(String(jobId));
    if (progress.status === 'SUCCEEDED') {
      ElMessage.success(progress.message || `导入成功，共 ${progress.successCount ?? 0} 条`);
      await handleQuery();
      importProgressVisible.value = false;
      return;
    }
    await handleImportFailure(progress);
  } catch (error) {
    console.error('导入诊疗目录失败:', error);
    ElMessage.error((error as Error)?.message || '导入失败，请稍后重试');
  } finally {
    importLoading.value = false;
    if (importProgress.value?.status === 'SUCCEEDED') {
      importProgress.value = null;
    }
  }
}

/** 批量启用所选诊疗 */
async function handleEnable() {
  if (selectedRows.value.every((row) => isServicePublicationActive(row))) {
    ElMessage.warning('请先选择要启用的数据');
    return;
  }

  try {
    const ids = selectedRows.value.map((row) => row.id).filter(Boolean);
    if (ids.length === 0) {
      ElMessage.warning('所选数据中没有有效的ID');
      return;
    }

    await startServiceCatalogApi(ids as string[]);
    ElMessage.success('启用成功');
    await handleQuery();
    await clearTableSelection();
  } catch (error) {
    console.error('启用失败:', error);
    ElMessage.error('启用失败，请稍后重试');
  }
}

/** 批量停用（剔除内置诊疗） */
async function handleDisable() {
  if (selectedRows.value.every((row) => isServicePublicationRetired(row))) {
    ElMessage.warning('请先选择要禁用的数据');
    return;
  }

  // 内置项不可停用：从批量中剔除并提示
  const builtInNames = selectedRows.value
    .filter((row) => isBuiltInServiceRow(row))
    .map((row) => String(row.name ?? '').trim())
    .filter(Boolean);
  if (builtInNames.length > 0) {
    ElMessage.warning(`${BUILT_IN_ACTIVITY_EDIT_HINT}：${builtInNames.join('、')}`);
  }
  const disableTargets = selectedRows.value.filter((row) => !isBuiltInServiceRow(row));
  if (disableTargets.length === 0) {
    return;
  }

  try {
    const ids = disableTargets.map((row) => row.id).filter(Boolean);
    if (ids.length === 0) {
      ElMessage.warning('所选数据中没有有效的ID');
      return;
    }

    await stopServiceCatalogApi(ids as string[]);
    ElMessage.success('禁用成功');
    await handleQuery();
    await clearTableSelection();
  } catch (error) {
    console.error('禁用失败:', error);
    ElMessage.error('禁用失败，请稍后重试');
  }
}

/** 行内启用单条诊疗 */
async function handleStart(row: ServiceCatalogItem) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
    return;
  }
  try {
    await startServiceCatalogApi([String(row.id)]);
    ElMessage.success('启用成功');
    void handleQuery();
  } catch (error) {
    console.error('启用失败:', error);
    ElMessage.error('启用失败，请稍后重试');
  }
}

/** 行内停用单条诊疗（内置项拦截） */
async function handleStop(row: ServiceCatalogItem) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
    return;
  }
  // Gate：内置诊疗禁止停用
  if (isBuiltInServiceRow(row)) {
    ElMessage.warning(BUILT_IN_ACTIVITY_EDIT_HINT);
    return;
  }
  try {
    await stopServiceCatalogApi([String(row.id)]);
    ElMessage.success('停用成功');
    void handleQuery();
  } catch (error) {
    console.error('停用失败:', error);
    ElMessage.error('停用失败，请稍后重试');
  }
}

/** 按 id 列表确认并删除 */
async function doDeleteByIds(ids: string[]) {
  if (ids.length === 0) {
    ElMessage.warning('请先选择要删除的数据');
    return;
  }
  await ElMessageBox.confirm(
    `确定要删除选中的 ${ids.length} 条诊疗项目吗？删除后无法恢复！`,
    '提示',
    {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    },
  );
  await deleteServiceCatalogApi(ids);
  ElMessage.success('删除成功');
  await handleQuery();
  await clearTableSelection();
}

/** 批量删除（剔除内置诊疗） */
async function handleDelete() {
  // 内置项不可删：从批量中剔除并提示
  const builtInNames = selectedRows.value
    .filter((row) => isBuiltInServiceRow(row))
    .map((row) => String(row.name ?? '').trim())
    .filter(Boolean);
  if (builtInNames.length > 0) {
    ElMessage.warning(`${BUILT_IN_ACTIVITY_EDIT_HINT}：${builtInNames.join('、')}`);
  }
  const ids = selectedRows.value
    .filter((row) => !isBuiltInServiceRow(row))
    .map((row) => row.id)
    .filter(Boolean)
    .map(String);
  try {
    await doDeleteByIds(ids);
  } catch (error: unknown) {
    if (error !== 'cancel') {
      console.error('删除失败:', error);
      const err = error as { msg?: string; message?: string };
      ElMessage.error(err.msg || err.message || '删除失败，请稍后重试');
    }
  }
}

/** 行内删除单条诊疗（内置项拦截） */
async function handleRowDelete(row: ServiceCatalogItem) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
    return;
  }
  // Gate：内置诊疗禁止删除
  if (isBuiltInServiceRow(row)) {
    ElMessage.warning(BUILT_IN_ACTIVITY_EDIT_HINT);
    return;
  }
  try {
    await doDeleteByIds([String(row.id)]);
  } catch (error: unknown) {
    if (error !== 'cancel') {
      console.error('删除失败:', error);
      const err = error as { msg?: string; message?: string };
      ElMessage.error(err.msg || err.message || '删除失败，请稍后重试');
    }
  }
}

/** 收费页等引导跳转：按 openId 打开编辑，或按 keyword 预填检索 */
async function applyRouteDeepLink() {
  const openId = String(route.query.openId ?? '').trim();
  const keyword = String(route.query.keyword ?? '').trim();
  if (keyword) {
    queryParams.value.keyword = keyword;
  }
  if (!openId && !keyword) {
    return;
  }
  if (openId) {
    try {
      const response = await getServiceCatalogApi({ id: openId });
      const item = (response.data ?? response) as ServiceCatalogItem;
      if (item?.id) {
        void handleEdit(item);
        const nextQuery = { ...route.query };
        delete nextQuery.openId;
        delete nextQuery.keyword;
        void router.replace({ path: route.path, query: nextQuery });
        return;
      }
    } catch (error) {
      console.warn('按 openId 打开诊疗目录失败，回落关键词检索', error);
    }
  }
  await handleQuery();
  if (openId || keyword) {
    const nextQuery = { ...route.query };
    delete nextQuery.openId;
    delete nextQuery.keyword;
    void router.replace({ path: route.path, query: nextQuery });
  }
}

/** 初始化选项并首查 */
async function initPage() {
  await loadInitOptions();
  const hasDeepLink = Boolean(
    String(route.query.openId ?? '').trim() || String(route.query.keyword ?? '').trim(),
  );
  if (hasDeepLink) {
    await applyRouteDeepLink();
    return;
  }
  await handleQuery();
}

watch(
  () => [route.query.openId, route.query.keyword],
  () => {
    if (String(route.query.openId ?? '').trim() || String(route.query.keyword ?? '').trim()) {
      void applyRouteDeepLink();
    }
  },
);

void initPage();
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <L2ListShell
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="请输入诊疗名称或编码"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="目录分类">
            <ElSelect
              v-model="queryParams.categoryCode"
              clearable
              filterable
              placeholder="请选择目录分类"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in categoryCodeOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="业务类型">
            <ElSelect
              v-model="queryParams.typeEnum"
              clearable
              filterable
              placeholder="请选择业务类型"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in typeEnumOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="启用状态">
            <ElSelect
              v-model="queryParams.statusEnum"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in statusOptions"
                :key="opt.value || 'all'"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="绑定子项">
            <ElSelect
              v-model="queryParams.childrenFlag"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in childrenFlagOptions"
                :key="opt.value || 'all'"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="医保对码">
            <ElSelect
              v-model="queryParams.ybMatchFlag"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in ybMatchOptions"
                :key="opt.value || 'all'"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="医保编码">
            <ElInput
              v-model="queryParams.ybNo"
              clearable
              placeholder="请输入医保编码"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleAdd">新增</ElButton>
        <ElButton type="primary" plain @click="handleOpenRebindDialog">换编码</ElButton>
        <ElButton :loading="importLoading" @click="handleDownloadImportTemplate">
          下载导入模板
        </ElButton>
        <ElButton :loading="importLoading" type="primary" plain @click="handleImportClick">
          导入
        </ElButton>
        <ElButton :loading="exportLoading" @click="handleExportCatalog">导出</ElButton>
        <ElButton type="success" @click="handleEnable">批量启用</ElButton>
        <ElButton type="warning" @click="handleDisable">批量停用</ElButton>
        <ElButton type="danger" @click="handleDelete">删除</ElButton>
        <input
          ref="importFileInputRef"
          type="file"
          accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
          class="sr-only"
          tabindex="-1"
          aria-hidden="true"
          @change="handleImportFileChange"
        />
      </template>

      <ElTable
        ref="tableRef"
        v-loading="loading"
        class="l2-med-table h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="id"
        highlight-current-row
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
        @selection-change="handleSelectionChange"
      >
        <ElTableColumn type="selection" width="48" align="center" fixed="left" />
        <ElTableColumn
          type="index"
          label="序号"
          width="56"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn
          prop="busNo"
          label="编码"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.busNo || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="name" label="项目名" min-width="220" align="center">
          <template #default="{ row }">
            <a
              href="javascript:void(0)"
              class="text-primary cursor-pointer hover:underline"
              @click="handleEdit(row)"
            >
              {{ row.name || '--' }}
            </a>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusEnum" label="状态" width="100" align="center">
          <template #default="{ row }">
            <StatusEnumTag :status-enum="row.statusEnum" :status-text="row.statusEnum_enumText" />
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="categoryCode_dictText"
          label="分类"
          min-width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.categoryCode_dictText || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="packageUnitCode_dictText"
          label="单位"
          width="88"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.packageUnitCode_dictText || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="childrenFlag" label="绑定子项" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="isChildrenBound(row.childrenFlag) ? 'success' : 'info'" effect="plain">
              {{ isChildrenBound(row.childrenFlag) ? '是' : '否' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="retailPrice"
          label="售价"
          min-width="100"
          align="right"
          header-align="right"
        >
          <template #default="{ row }">
            {{ formatRetailPrice(row.retailPrice) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="ybMatchFlag" label="是否对码" width="90" align="center">
          <template #default="{ row }">
            {{ formatYbMatchedText(row.ybMatchFlag) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="createdAt" label="创建时间" width="170" align="center">
          <template #default="{ row }">
            {{ formatCreatedAt(row.createdAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="180" align="center" fixed="right">
          <template #default="{ row }">
            <div class="flex items-center justify-center gap-1">
              <ElButton type="primary" link @click="handleEdit(row)">编辑</ElButton>
              <ElButton
                v-if="!isServicePublicationActive(row)"
                type="success"
                link
                @click="handleStart(row)"
              >
                启用
              </ElButton>
              <ElButton
                v-else-if="isServicePublicationActive(row) && !isBuiltInServiceRow(row)"
                type="warning"
                link
                @click="handleStop(row)"
              >
                停用
              </ElButton>
              <ElButton
                v-if="!isBuiltInServiceRow(row)"
                type="danger"
                link
                @click="handleRowDelete(row)"
              >
                删除
              </ElButton>
            </div>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <EditDialog
      v-model:visible="editDialogVisible"
      :form-data="editFormData"
      :init-options="initOptions"
      :record-ids="catalogNavIds"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :list-total="total"
      :navigating="catalogNavLoading"
      @navigate="handleNavigateRecord"
      @success="handleEditSuccess"
    />

    <BuiltInBusNoRebindDialog
      v-model="rebindDialogVisible"
      @success="handleRebindSuccess"
    />

    <ElDialog
      v-model="importProgressVisible"
      title="诊疗目录导入"
      width="480px"
      :close-on-click-modal="false"
      :close-on-press-escape="!importLoading"
      :show-close="!importLoading"
    >
      <div class="space-y-3">
        <ElProgress
          :percentage="importProgressPercent"
          :status="importProgressBarStatus"
          :stroke-width="16"
          striped
          striped-flow
        />
        <p class="text-sm text-[var(--el-text-color-regular)]">{{ importProgressText }}</p>
        <ul
          v-if="importProgress?.errorMessages?.length"
          class="max-h-40 list-disc overflow-y-auto pl-5 text-sm text-[var(--el-color-danger)]"
        >
          <li v-for="(line, idx) in importProgress.errorMessages" :key="idx">
            {{ line }}
          </li>
        </ul>
      </div>
      <template #footer>
        <ElButton v-if="!importLoading" type="primary" @click="importProgressVisible = false">
          关闭
        </ElButton>
      </template>
    </ElDialog>
  </Page>
</template>
