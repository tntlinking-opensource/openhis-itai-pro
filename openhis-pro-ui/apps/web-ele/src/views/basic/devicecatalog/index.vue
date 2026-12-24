<script lang="ts" setup>
/**
 * 耗材目录列表（L2）：L2ListShell + L2QueryBar，弹窗编辑与导入导出。
 */
import type { DeviceCatalogInitResponse, DeviceCatalogItem } from '#/api';
import type { DeviceCatalogImportProgressResult } from '#/api';

import { computed, onActivated, ref } from 'vue';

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
  batchStartDeviceCatalogApi,
  batchStopDeviceCatalogApi,
  deleteDeviceCatalogApi,
  downloadDeviceCatalogImportErrorFileApi,
  downloadDeviceCatalogImportTemplateApi,
  exportDeviceCatalogApi,
  getImportDeviceCatalogProgressApi,
  initDeviceCatalogApi,
  pageDeviceCatalogApi,
  startImportDeviceCatalogApi,
} from '#/api';
import { PublicationStatusCode } from '#/constants/domain/publication-status';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { DEVICE_CATALOG_EXPORT_COLUMNS } from '#/utils/export/catalog-excel-export-columns';
import { downloadBinaryExportFile } from '#/utils/export/download-binary-export';
import { formatMoneyDisplay } from '#/utils/format/money-scale';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import CatalogLotPriceDialog from '../catalog/catalog-lot-price-dialog.vue';
import { resolveCatalogRecordNavigation } from '../catalog/catalog-record-nav';
import DeviceCatalogEditDialog from './[id]/index.vue';

defineOptions({ name: 'BasicDeviceCatalogIndex' });

interface CategoryOptionItem {
  children?: CategoryOptionItem[];
  info?: string;
  label?: string;
  name?: string;
  text?: string;
  value: number | string;
}

interface SelectOption {
  label: string;
  value: string;
}

/** 耗材发布态是否视为「已启用」（含历史数值码） */
function isDevicePublicationActive(row: DeviceCatalogItem): boolean {
  const status = row.statusEnum;
  if (
    status === PublicationStatusCode.INACTIVE ||
    status === PublicationStatusCode.DISCARDED ||
    status === 3 ||
    status === '3'
  ) {
    return false;
  }
  return (
    status === PublicationStatusCode.ACTIVE ||
    status === 1 ||
    status === '1' ||
    status === 2 ||
    status === '2'
  );
}

const queryParams = ref({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  /** 耗材分类筛选；空字符串表示「全部」 */
  categoryCode: '',
  /** 耗材种类（device_type_code）；空字符串表示「全部」 */
  typeCode: '',
  /** 启用状态；空字符串表示「全部」 */
  statusEnum: '' as string,
  /** 医保对码；空字符串表示「全部」；'true'/'false' 传布尔 */
  ybMatchFlag: '' as string,
  /** 医保编码模糊；空表示不限 */
  ybNo: '' as string,
});

const tableData = ref<DeviceCatalogItem[]>([]);
const loading = ref(false);
const total = ref(0);
const selectedRows = ref<DeviceCatalogItem[]>([]);
const tableRef = ref<InstanceType<typeof ElTable> | null>(null);

const initOptions = ref<DeviceCatalogInitResponse>({} as DeviceCatalogInitResponse);
const catalogEditOpen = ref(false);
const catalogEditId = ref<string>('');

/** 当前页耗材 id，供编辑弹窗上下翻 */
const catalogNavIds = computed(() =>
  tableData.value.map((row) => String(row.id ?? '').trim()).filter(Boolean),
);

const catalogNavLoading = ref(false);

const lotPriceOpen = ref(false);
const lotPriceItemId = ref('');
const lotPriceItemName = ref('');

const importFileInputRef = ref<HTMLInputElement | null>(null);
const importLoading = ref(false);
const exportLoading = ref(false);
const importProgressVisible = ref(false);
const importProgress = ref<DeviceCatalogImportProgressResult | null>(null);

const PROGRESS_POLL_INTERVAL_MS = 500;

const statusOptions: SelectOption[] = [
  { label: '全部', value: '' },
  { label: '已启用', value: PublicationStatusCode.ACTIVE },
  { label: '已停用', value: PublicationStatusCode.INACTIVE },
];

const ybMatchOptions: SelectOption[] = [
  { label: '全部', value: '' },
  { label: '已对码', value: 'true' },
  { label: '未对码', value: 'false' },
];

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

/** 将树形分类选项展平为下拉框选项（保留层级缩进） */
function flattenCategorySelectOptions(
  options: CategoryOptionItem[] | null | undefined,
  depth = 0,
): SelectOption[] {
  if (!options || !Array.isArray(options)) {
    return [];
  }
  const prefix = depth > 0 ? `${'　'.repeat(depth)}` : '';
  const result: SelectOption[] = [];
  for (const item of options) {
    const label = item.label || item.info || item.text || item.name || String(item.value);
    result.push({ label: `${prefix}${label}`, value: String(item.value) });
    if (item.children?.length) {
      result.push(...flattenCategorySelectOptions(item.children, depth + 1));
    }
  }
  return result;
}

const categoryCodeOptions = computed(() =>
  flattenCategorySelectOptions(
    initOptions.value?.deviceCategories as CategoryOptionItem[] | undefined,
  ),
);

/** 耗材种类（取药路由 device_type_code） */
const typeCodeOptions = computed(() =>
  flattenCategorySelectOptions(
    initOptions.value?.equipmentTypes as CategoryOptionItem[] | undefined,
  ),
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

/** 价格列：金额/单位 */
function formatRetailPriceWithUnit(price: unknown, unitText: unknown): string {
  if (price === null || price === undefined || price === '') {
    return '--';
  }
  const num = Number(price);
  const formatted = Number.isFinite(num) ? formatMoneyDisplay(num) : String(price);
  const unit = typeof unitText === 'string' && unitText.trim() ? unitText.trim() : '';
  return unit ? `${formatted}/${unit}` : formatted;
}

/** 与药品目录列表一致：启用绿、停用橙、作废红描边 */
function getStatusTagType(statusEnum: unknown): 'danger' | 'info' | 'success' | 'warning' {
  if (statusEnum === PublicationStatusCode.ACTIVE) {
    return 'success';
  }
  if (statusEnum === PublicationStatusCode.INACTIVE) {
    return 'warning';
  }
  if (statusEnum === PublicationStatusCode.DISCARDED) {
    return 'danger';
  }
  return 'info';
}

/** 序号（跨页连续） */
function rowIndexMethod(index: number): number {
  return (queryParams.value.pageNo - 1) * queryParams.value.pageSize + index + 1;
}

function sleep(ms: number) {
  return new Promise<void>((resolve) => {
    setTimeout(resolve, ms);
  });
}

function isTooManyRequestsError(error: unknown): boolean {
  const err = error as { response?: { status?: number }; status?: number };
  return err?.response?.status === 429 || err?.status === 429;
}

/** File → 纯 base64 */
function readFileAsBase64(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      const result = String(reader.result || '');
      const comma = result.indexOf(',');
      if (comma >= 0) {
        resolve(result.slice(comma + 1));
        return;
      }
      resolve(result);
    };
    reader.onerror = () => reject(reader.error || new Error('读取文件失败'));
    reader.readAsDataURL(file);
  });
}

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

/** 耗材种类筛选归一（与分类同口径） */
function normalizeTypeCodeForApi(raw: unknown): string | undefined {
  return normalizeCategoryCodeForApi(raw);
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

/** 发布状态筛选归一：空/全部 → undefined */
function normalizeStatusEnumForApi(raw: unknown): string | undefined {
  if (raw === undefined || raw === null) {
    return undefined;
  }
  const s = String(raw).trim();
  return s === '' ? undefined : s;
}

/** 拉取列表 */
async function handleQuery() {
  loading.value = true;
  try {
    const response = await pageDeviceCatalogApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      keyword: queryParams.value.keyword || undefined,
      categoryCode: normalizeCategoryCodeForApi(queryParams.value.categoryCode),
      typeCode: normalizeTypeCodeForApi(queryParams.value.typeCode),
      statusEnum: normalizeStatusEnumForApi(queryParams.value.statusEnum),
      ybMatchFlag: normalizeYbMatchFlagForApi(queryParams.value.ybMatchFlag),
      ybNo: normalizeYbNoForApi(queryParams.value.ybNo),
    });

    const parsed = parsePagedRowsFromApiData<DeviceCatalogItem>(response.data);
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
    typeCode: '',
    statusEnum: '',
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

/** 关键词/医保编码回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 分页变更 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void handleQuery();
}

/** 勾选变更 */
function handleSelectionChange(selection: DeviceCatalogItem[]) {
  selectedRows.value = selection;
}

/** 清空表格勾选 */
function clearSelection() {
  selectedRows.value = [];
  tableRef.value?.clearSelection();
}

/** 打开新增/编辑弹窗 */
function openCatalogEditor(id: string) {
  catalogEditId.value = id;
  catalogEditOpen.value = true;
}

/** 弹窗上一个/下一个：同页切 id，边界则翻页后再开相邻记录 */
async function handleCatalogNavigate(direction: -1 | 1) {
  const plan = resolveCatalogRecordNavigation({
    recordIds: catalogNavIds.value,
    currentId: catalogEditId.value,
    direction,
    pageNo: queryParams.value.pageNo,
    pageSize: queryParams.value.pageSize,
    listTotal: total.value,
  });
  if (plan.kind === 'none') {
    return;
  }
  if (plan.kind === 'same-page') {
    openCatalogEditor(plan.id);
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
    openCatalogEditor(targetId);
  } finally {
    catalogNavLoading.value = false;
  }
}

function handleAdd() {
  openCatalogEditor('new');
}

function handleRowClick(row: DeviceCatalogItem) {
  openCatalogEditor(String(row.id || ''));
}

/** 编辑弹窗保存成功后刷新列表 */
function handleCatalogFormSuccess() {
  void handleQuery();
}

/** 打开批号价格查看弹窗 */
function handleViewLotPrices(row: DeviceCatalogItem) {
  const id = String(row.id || '');
  if (!id) {
    ElMessage.warning('缺少耗材ID');
    return;
  }
  lotPriceItemId.value = id;
  lotPriceItemName.value = typeof row.name === 'string' ? row.name : '';
  lotPriceOpen.value = true;
}

async function handleDownloadImportTemplate() {
  try {
    const data = await downloadDeviceCatalogImportTemplateApi();
    if (!data?.fileBytes?.trim()) {
      ElMessage.warning('模板内容为空，请稍后重试');
      return;
    }
    downloadBinaryExportFile(data, data.fileName ?? '耗材目录导入模板_v1.1.xlsx');
    ElMessage.success('模板已下载');
  } catch (error) {
    console.error('下载导入模板失败:', error);
    ElMessage.error('下载导入模板失败，请稍后重试');
  }
}

/**
 * 按当前筛选导出耗材目录（与导入模板同列；超上限时后端 truncated）
 */
async function handleExportCatalog() {
  exportLoading.value = true;
  try {
    const result = await exportDeviceCatalogApi({
      keyword: queryParams.value.keyword || undefined,
      categoryCode: normalizeCategoryCodeForApi(queryParams.value.categoryCode),
      typeCode: normalizeTypeCodeForApi(queryParams.value.typeCode),
      statusEnum: normalizeStatusEnumForApi(queryParams.value.statusEnum),
      ybMatchFlag: normalizeYbMatchFlagForApi(queryParams.value.ybMatchFlag),
      ybNo: normalizeYbNoForApi(queryParams.value.ybNo),
      exportColumns: DEVICE_CATALOG_EXPORT_COLUMNS,
    });
    if (!result?.fileBytes?.trim()) {
      ElMessage.warning('导出内容为空');
      return;
    }
    downloadBinaryExportFile(result, result.fileName ?? '耗材目录导出.xlsx');
    if (result.truncated) {
      ElMessage.warning(
        `已导出 ${result.exportedRowCount ?? 0} 条（已达上限，结果已截断，请缩小筛选后再导）`,
      );
      return;
    }
    ElMessage.success(`已导出 ${result.exportedRowCount ?? 0} 条`);
  } catch (error) {
    console.error('导出耗材目录失败:', error);
    ElMessage.error('导出失败，请稍后重试');
  } finally {
    exportLoading.value = false;
  }
}

function handleImportClick() {
  importFileInputRef.value?.click();
}

async function pollImportUntilSettled(jobId: string): Promise<DeviceCatalogImportProgressResult> {
  const maxRounds = 3600;
  for (let i = 0; i < maxRounds; i += 1) {
    try {
      const progress = await getImportDeviceCatalogProgressApi(jobId);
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

async function handleImportFailure(progress: DeviceCatalogImportProgressResult) {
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
      const fileResult = await downloadDeviceCatalogImportErrorFileApi(token);
      if (!fileResult?.fileBytes?.trim()) {
        ElMessage.warning('错误标注文件为空或已过期');
        return;
      }
      downloadBinaryExportFile(fileResult, fileResult.fileName ?? '耗材目录导入_错误标注.xlsx');
    } catch (boxError) {
      if (boxError !== 'cancel') {
        console.error('下载错误标注表失败:', boxError);
      }
    }
    return;
  }
  ElMessage.error(message);
}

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
    const started = await startImportDeviceCatalogApi({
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
    console.error('导入耗材目录失败:', error);
    ElMessage.error((error as Error)?.message || '导入失败，请稍后重试');
  } finally {
    importLoading.value = false;
    if (importProgress.value?.status === 'SUCCEEDED') {
      importProgress.value = null;
    }
  }
}

async function doDeleteByIds(ids: string[]) {
  if (ids.length === 0) {
    ElMessage.warning('请先选择要删除的数据');
    return;
  }
  await ElMessageBox.confirm(`确定要删除选中的 ${ids.length} 条耗材吗？删除后无法恢复！`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning',
  });
  await deleteDeviceCatalogApi(ids);
  ElMessage.success('删除成功');
  await handleQuery();
  clearSelection();
}

async function handleDelete() {
  const ids = selectedRows.value
    .map((item) => item.id)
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

async function handleEnable() {
  const ids = selectedRows.value.map((item) => item.id).filter(Boolean);
  if (ids.length === 0) {
    ElMessage.warning('请先选择要启用的数据');
    return;
  }
  try {
    await batchStartDeviceCatalogApi(ids.map(String));
    ElMessage.success('启用成功');
    await handleQuery();
    clearSelection();
  } catch (error) {
    console.error('启用失败:', error);
    ElMessage.error('启用失败，请稍后重试');
  }
}

async function handleDisable() {
  const ids = selectedRows.value.map((item) => item.id).filter(Boolean);
  if (ids.length === 0) {
    ElMessage.warning('请先选择要停用的数据');
    return;
  }
  try {
    await batchStopDeviceCatalogApi(ids.map(String));
    ElMessage.success('停用成功');
    await handleQuery();
    clearSelection();
  } catch (error) {
    console.error('停用失败:', error);
    ElMessage.error('停用失败，请稍后重试');
  }
}

async function handleStart(row: DeviceCatalogItem) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
    return;
  }
  try {
    await batchStartDeviceCatalogApi([String(row.id)]);
    ElMessage.success('启用成功');
    void handleQuery();
  } catch (error) {
    console.error('启用失败:', error);
    ElMessage.error('启用失败，请稍后重试');
  }
}

async function handleStop(row: DeviceCatalogItem) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
    return;
  }
  try {
    await batchStopDeviceCatalogApi([String(row.id)]);
    ElMessage.success('停用成功');
    void handleQuery();
  } catch (error) {
    console.error('停用失败:', error);
    ElMessage.error('停用失败，请稍后重试');
  }
}

async function handleRowDelete(row: DeviceCatalogItem) {
  if (!row.id) {
    ElMessage.warning('缺少ID');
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

/** 初始化下拉选项并首查 */
async function initPage() {
  try {
    const res = await initDeviceCatalogApi();
    const data: DeviceCatalogInitResponse =
      ((res as unknown as { data?: DeviceCatalogInitResponse })
        ?.data as DeviceCatalogInitResponse) ||
      (res as unknown as DeviceCatalogInitResponse) ||
      ({} as DeviceCatalogInitResponse);
    initOptions.value = data;
  } catch (error) {
    console.error('加载初始化数据失败:', error);
  }
  await handleQuery();
}

onActivated(() => {
  const needRefresh = sessionStorage.getItem('deviceCatalogRefresh');
  if (needRefresh === 'true') {
    sessionStorage.removeItem('deviceCatalogRefresh');
    void handleQuery();
  }
});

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
              placeholder="请输入耗材名称或编码"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="耗材分类">
            <ElSelect
              v-model="queryParams.categoryCode"
              clearable
              filterable
              placeholder="请选择耗材分类"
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
          <L2QueryField label="耗材种类">
            <ElSelect
              v-model="queryParams.typeCode"
              clearable
              filterable
              placeholder="请选择耗材种类"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in typeCodeOptions"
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
          width="150"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.busNo || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="name" label="项目名" min-width="160" align="center">
          <template #default="{ row }">
            <a
              href="javascript:void(0)"
              class="text-primary cursor-pointer hover:underline"
              @click="handleRowClick(row)"
            >
              {{ row.name || '--' }}
            </a>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="specification"
          label="规格"
          width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.specification || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusEnum" label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag
              :type="getStatusTagType(row.statusEnum)"
              :effect="row.statusEnum === PublicationStatusCode.DISCARDED ? 'plain' : 'dark'"
            >
              {{ row.statusEnum_enumText || '未知' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="categoryCode_dictText"
          label="分类"
          width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.categoryCode_dictText || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="typeCode_dictText"
          label="种类"
          width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.typeCode_dictText || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="manufacturerText"
          label="生产厂家"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.manufacturerText || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="retailPrice"
          label="价格"
          width="120"
          align="right"
          header-align="right"
        >
          <template #default="{ row }">
            {{ formatRetailPriceWithUnit(row.retailPrice, row.packageUnitCode_dictText) }}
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
        <ElTableColumn label="操作" width="260" align="center" fixed="right">
          <template #default="{ row }">
            <div class="flex items-center justify-center gap-1">
              <ElButton type="primary" link @click="handleRowClick(row)">编辑</ElButton>
              <ElButton type="primary" link @click="handleViewLotPrices(row)">价格</ElButton>
              <ElButton
                v-if="!isDevicePublicationActive(row)"
                type="success"
                link
                @click="handleStart(row)"
              >
                启用
              </ElButton>
              <ElButton v-else type="warning" link @click="handleStop(row)">停用</ElButton>
              <ElButton type="danger" link @click="handleRowDelete(row)">删除</ElButton>
            </div>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <DeviceCatalogEditDialog
      v-model="catalogEditOpen"
      :catalog-id="catalogEditId"
      :init-options-source="initOptions"
      :record-ids="catalogNavIds"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :list-total="total"
      :navigating="catalogNavLoading"
      @navigate="handleCatalogNavigate"
      @success="handleCatalogFormSuccess"
    />

    <CatalogLotPriceDialog
      v-model="lotPriceOpen"
      catalog-type="device"
      :item-id="lotPriceItemId"
      :item-name="lotPriceItemName"
    />

    <ElDialog
      v-model="importProgressVisible"
      title="耗材目录导入"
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
