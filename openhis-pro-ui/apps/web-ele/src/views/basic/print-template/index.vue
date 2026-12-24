<script lang="ts" setup>
/**
 * 打印管理 · 打印模板列表（L2）：删 TableLayout，换 L2ListShell。
 */
import type { PrtTemplateListItem, QueryPrtTemplatePageParams } from '#/api/print/print-template';

import { onActivated, onMounted, ref, useTemplateRef } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElSpace,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  createBlankDraftApi,
  deleteTemplateApi,
  ensureWritableDraftApi,
  getByBusNoApi,
  publishTemplateApi,
  queryPrintTemplatePageApi,
  saveDraftApi,
} from '#/api/print/print-template';
import JsonEditorDialog from '#/hiprint/components/JsonEditorDialog.vue';
import PreviewDialog from '#/hiprint/components/PreviewDialog.vue';
import { buildPreviewPrintData } from '#/hiprint/utils/print-data';
import { readPrintJsonFromTemplateDto, validatePrintJson } from '#/hiprint/utils/print-json';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { PRINT_SCENARIO_ITEMS } from '#/utils/print/constants/print-scenario-labels';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'BasicPrintTemplateIndex' });

const router = useRouter();

const STATUS_OPTIONS = [
  { label: '全部（不含归档）', value: '' },
  { label: '草稿', value: 'draft' },
  { label: '已发布', value: 'published' },
  { label: '已归档', value: 'archived' },
];

const queryParams = ref<QueryPrtTemplatePageParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  status: '',
});

const tableData = ref<PrtTemplateListItem[]>([]);
const loading = ref(false);
const total = ref(0);

const scenarioPresetOptions = PRINT_SCENARIO_ITEMS.map((item) => ({
  label: `${item.label} (${item.scenarioCode})`,
  value: item.scenarioCode,
}));

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (queryParams.value.pageNo - 1) * (queryParams.value.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 状态 Tag 类型 */
function statusTagType(status?: string): 'info' | 'success' | 'warning' {
  switch (status) {
    case 'draft': {
      return 'warning';
    }
    case 'published': {
      return 'success';
    }
    default: {
      return 'info';
    }
  }
}

/** 状态展示文案 */
function statusLabel(status?: string, _hasDraft?: boolean, version?: number): string {
  switch (status) {
    case 'archived': {
      return '已归档';
    }
    case 'draft': {
      if (version !== null && version !== undefined && version > 0) {
        return `草稿中（基于 v${version}）`;
      }
      return '草稿';
    }
    case 'published': {
      return `已发布 v${version ?? '-'}`;
    }
    default: {
      return status ?? '--';
    }
  }
}

/** 分页拉模板列表 */
async function loadData() {
  loading.value = true;
  try {
    const payload = { ...queryParams.value };
    if (!payload.status) {
      delete payload.status;
    }
    if (!payload.keyword) {
      delete payload.keyword;
    }
    const res = await queryPrintTemplatePageApi(payload);
    const { content, totalCount } = parsePagedRowsFromApiData<PrtTemplateListItem>(res);
    tableData.value = content;
    total.value = totalCount;
  } catch {
    ElMessage.error('查询失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 查询回第一页 */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void loadData();
}

/** 关键词回车 */
function handleKeywordEnter() {
  handleSearch();
}

/** 状态下拉变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    status: '',
  };
  void loadData();
}

/** 底栏分页 */
function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.value.pageNo = pagination.page;
  queryParams.value.pageSize = pagination.limit;
  void loadData();
}

const createVisible = ref(false);
const createForm = ref({ name: '', scenarioCode: '' });
const createLoading = ref(false);

const scenarioVisible = ref(false);
const scenarioLoading = ref(false);
const scenarioForm = ref({ busNo: '', name: '', scenarioCode: '' });

const jsonEditorRef = useTemplateRef<InstanceType<typeof JsonEditorDialog>>('jsonEditorRef');
const previewRef = useTemplateRef<InstanceType<typeof PreviewDialog>>('previewRef');
const jsonEditLoadingBusNo = ref<null | string>(null);
const previewLoadingBusNo = ref<null | string>(null);
const jsonSaveLoading = ref(false);
/** 当前 JSON 编辑上下文（保存草稿时带回 name / samplePrintData） */
const editingDraftMeta = ref<null | {
  busNo: string;
  id?: string;
  name?: string;
  samplePrintData?: Record<string, unknown>;
  scenarioCode?: string;
}>(null);

function openCreate() {
  createForm.value = { name: '', scenarioCode: '' };
  createVisible.value = true;
}

async function submitCreate() {
  const name = createForm.value.name?.trim();
  const scenarioCode = createForm.value.scenarioCode?.trim();
  createLoading.value = true;
  try {
    const dto = await createBlankDraftApi({
      ...(name ? { name } : {}),
      ...(scenarioCode ? { scenarioCode } : {}),
    });
    createVisible.value = false;
    ElMessage.success('已创建空白草稿');
    const busNo = dto.busNo?.trim();
    if (busNo) {
      router.push({ path: '/basic/print-design', query: { busNo } });
      return;
    }
    await loadData();
  } catch {
    ElMessage.error('创建失败');
  } finally {
    createLoading.value = false;
  }
}

async function handlePublish(row: PrtTemplateListItem) {
  if (!row.busNo || !row.hasDraft) {
    ElMessage.warning('无草稿可发布，请先设计并保存');
    return;
  }
  try {
    await publishTemplateApi(row.busNo);
    ElMessage.success('发布成功');
    await loadData();
  } catch {
    ElMessage.error('发布失败');
  }
}

/** 进入设计器：只读加载已发布/草稿内容，保存时才 fork 草稿 */
function goDesign(row: PrtTemplateListItem): void {
  const busNo = row.busNo?.trim();
  if (!busNo) {
    return;
  }
  if (row.status === 'archived') {
    ElMessage.warning('已归档模板不可编辑');
    return;
  }
  router.push({ path: '/basic/print-design', query: { busNo } });
}

/** 拉取已发布/当前生效模板并打开预览（只读，不 fork 草稿） */
async function handlePreview(row: PrtTemplateListItem): Promise<void> {
  const busNo = row.busNo?.trim();
  if (!busNo) {
    return;
  }
  previewLoadingBusNo.value = busNo;
  try {
    const dto = await getByBusNoApi(busNo);
    const printJson = readPrintJsonFromTemplateDto(dto);
    const printData = buildPreviewPrintData(printJson, { samplePrintData: dto.samplePrintData });
    await previewRef.value?.show(printJson, printData);
  } catch {
    ElMessage.error('预览加载失败');
  } finally {
    previewLoadingBusNo.value = null;
  }
}

/** 删除租户自建模板 */
async function handleDelete(row: PrtTemplateListItem): Promise<void> {
  if (!row.busNo) {
    return;
  }
  if (!row.deletable) {
    ElMessage.warning('出厂模板不可删除');
    return;
  }
  try {
    await ElMessageBox.confirm(
      `确认删除模板「${row.name || row.busNo}」？删除后不可恢复。`,
      '删除确认',
      { type: 'warning' },
    );
    await deleteTemplateApi(row.busNo);
    ElMessage.success('已删除');
    await loadData();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('删除失败');
    }
  }
}

/** 拉取模板内容并打开 PrintJson 编辑器（打开时不 fork，保存时再 fork） */
async function handleEditJson(row: PrtTemplateListItem) {
  const busNo = row.busNo?.trim();
  if (!busNo) {
    return;
  }
  if (row.status === 'archived') {
    ElMessage.warning('已归档模板不可编辑');
    return;
  }
  jsonEditLoadingBusNo.value = busNo;
  try {
    const dto = await getByBusNoApi(busNo);
    editingDraftMeta.value = {
      id: dto.id,
      busNo,
      name: dto.name ?? row.name,
      scenarioCode: dto.scenarioCode ?? row.scenarioCode,
      samplePrintData: dto.samplePrintData,
    };
    jsonEditorRef.value?.open(readPrintJsonFromTemplateDto(dto), `编辑 PrintJson · ${busNo}`);
  } catch {
    ElMessage.error('加载模板失败');
    editingDraftMeta.value = null;
  } finally {
    jsonEditLoadingBusNo.value = null;
  }
}

/** 校验 JSON 后保存草稿（IF-BAS-PRT-14） */
async function handleApplyPrintJson(printJson: Record<string, unknown>) {
  const meta = editingDraftMeta.value;
  if (!meta?.busNo) {
    return;
  }
  try {
    validatePrintJson(printJson);
  } catch (error) {
    const message = error instanceof Error ? error.message : 'PrintJson 校验失败';
    ElMessage.error(message);
    return;
  }
  jsonSaveLoading.value = true;
  try {
    const draft = await ensureWritableDraftApi(meta.busNo);
    await saveDraftApi({
      id: draft.id,
      busNo: meta.busNo,
      name: draft.name ?? meta.name,
      scenarioCode: draft.scenarioCode ?? meta.scenarioCode,
      PrintJson: printJson,
      samplePrintData: meta.samplePrintData ?? draft.samplePrintData,
    });
    ElMessage.success('已保存草稿');
    editingDraftMeta.value = null;
    await loadData();
  } catch {
    ElMessage.error('保存失败');
  } finally {
    jsonSaveLoading.value = false;
  }
}

/** 打开场景码编辑弹窗（只读列表数据，不 fork 草稿） */
function openScenarioDialog(row: PrtTemplateListItem): void {
  const busNo = row.busNo?.trim();
  if (!busNo) {
    return;
  }
  if (row.status === 'archived') {
    ElMessage.warning('已归档模板不可编辑');
    return;
  }
  scenarioForm.value = {
    busNo,
    name: row.name ?? '',
    scenarioCode: row.scenarioCode ?? '',
  };
  scenarioVisible.value = true;
}

/** 保存场景码到草稿（点保存时才 fork） */
async function submitScenarioCode(): Promise<void> {
  const busNo = scenarioForm.value.busNo?.trim();
  if (!busNo) {
    return;
  }
  scenarioLoading.value = true;
  try {
    const draft = await ensureWritableDraftApi(busNo);
    await saveDraftApi({
      id: draft.id,
      busNo,
      name: draft.name ?? scenarioForm.value.name,
      scenarioCode: scenarioForm.value.scenarioCode?.trim() || undefined,
      PrintJson: draft.PrintJson ?? { schemaVersion: 1, engine: 'Print', panels: [] },
      samplePrintData: draft.samplePrintData,
    });
    scenarioVisible.value = false;
    ElMessage.success('场景码已保存');
    await loadData();
  } catch {
    ElMessage.error('保存失败');
  } finally {
    scenarioLoading.value = false;
  }
}

onMounted(() => {
  loadData();
});

onActivated(() => {
  loadData();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <L2ListShell
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize || 20"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="编号 / 场景码 / 名称"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="queryParams.status"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in STATUS_OPTIONS"
                :key="item.value || 'all'"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="openCreate">新建模板</ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="busNo"
        highlight-current-row
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
      >
        <ElTableColumn
          type="index"
          label="序号"
          width="56"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn
          prop="busNo"
          label="模板编号"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.busNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="scenarioCode"
          label="场景码"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.scenarioCode) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="name" label="名称" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.name) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="status" label="状态" width="160" align="center">
          <template #default="{ row }">
            <ElTag :type="statusTagType(row.status)" effect="plain">
              {{ statusLabel(row.status, row.hasDraft, row.version) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="version" label="发布版本" width="88" align="center">
          <template #default="{ row }">
            {{ row.version != null ? `v${row.version}` : '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="schemaVersion" label="结构版本" width="90" align="center">
          <template #default="{ row }">
            {{ row.schemaVersion ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="440" align="center" fixed="right">
          <template #default="{ row }">
            <ElSpace wrap>
              <ElButton
                link
                type="primary"
                :loading="previewLoadingBusNo === row.busNo"
                @click="handlePreview(row)"
              >
                预览
              </ElButton>
              <ElButton
                link
                type="primary"
                :disabled="row.status === 'archived'"
                @click="openScenarioDialog(row)"
              >
                场景码
              </ElButton>
              <ElButton
                link
                type="primary"
                :disabled="row.status === 'archived'"
                @click="goDesign(row)"
              >
                设计
              </ElButton>
              <ElButton
                link
                type="primary"
                :loading="jsonEditLoadingBusNo === row.busNo"
                :disabled="row.status === 'archived' || jsonSaveLoading"
                @click="handleEditJson(row)"
              >
                编辑 JSON
              </ElButton>
              <ElButton link type="warning" :disabled="!row.hasDraft" @click="handlePublish(row)">
                发布
              </ElButton>
              <ElButton link type="danger" :disabled="!row.deletable" @click="handleDelete(row)">
                删除
              </ElButton>
            </ElSpace>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog v-model="createVisible" title="新建空白模板" width="480px" destroy-on-close>
      <ElForm label-width="88px">
        <ElFormItem label="名称">
          <ElInput v-model="createForm.name" placeholder="如：门诊处方" />
        </ElFormItem>
        <ElFormItem label="场景码">
          <ElInput
            v-model="createForm.scenarioCode"
            placeholder="如：outpatient.rx.print（可选）"
            clearable
          />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="createVisible = false">取消</ElButton>
        <ElButton :loading="createLoading" type="primary" @click="submitCreate">确定</ElButton>
      </template>
    </ElDialog>

    <ElDialog v-model="scenarioVisible" title="编辑场景码" width="520px" destroy-on-close>
      <ElForm label-width="88px">
        <ElFormItem label="模板">
          <span>{{ scenarioForm.name || scenarioForm.busNo }}</span>
        </ElFormItem>
        <ElFormItem label="场景码">
          <ElInput
            v-model="scenarioForm.scenarioCode"
            placeholder="如：outpatient.rx.print，留空表示不关联业务场景"
            clearable
          />
        </ElFormItem>
        <ElFormItem label-width="0">
          <ElSpace wrap>
            <ElButton
              v-for="item in scenarioPresetOptions"
              :key="item.value"
              @click="scenarioForm.scenarioCode = item.value"
            >
              {{ item.label }}
            </ElButton>
          </ElSpace>
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="scenarioVisible = false">取消</ElButton>
        <ElButton :loading="scenarioLoading" type="primary" @click="submitScenarioCode">
          保存
        </ElButton>
      </template>
    </ElDialog>

    <JsonEditorDialog ref="jsonEditorRef" @apply="handleApplyPrintJson" />
    <PreviewDialog ref="previewRef" />
  </Page>
</template>
