<script setup lang="ts">
/**
 * 病案首页病理诊断选码弹窗：仅「肿瘤形态学目录」（tumor_morph / 医保 1313）。
 * 支持表格多选；确认回填多条，由父组件与自由文本混用追加。
 */
import type { DiagnosisCatalogItem } from '#/api';

import { nextTick, ref, watch } from 'vue';

import {
  ElButton,
  ElDialog,
  ElInput,
  ElMessage,
  ElPagination,
  ElTable,
  ElTableColumn,
} from 'element-plus';

import { pageDiagnosisCatalogApi } from '#/api';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

/** 与诊断选码弹窗同套外挂布局，保证检索行/结果行风格一致 */
import '#/components/doctor-station/diagnosis/components/diagnosis-picker-dialog.css';

defineOptions({ name: 'MrmsTumorMorphPicker' });

/** 术语：肿瘤形态学目录 */
const SOURCE_TUMOR_MORPH = 'tumor_morph';

export interface TumorMorphPickPayload {
  code: string;
  name: string;
  id?: string;
  ybNo?: string;
}

/** 列表行 */
interface TumorMorphRow {
  id: string;
  code: string;
  name: string;
  ybNo: string;
  pyStr: string;
}

const props = defineProps<{
  modelValue: boolean;
}>();

const emit = defineEmits<{
  'update:modelValue': [value: boolean];
  /** 多选确认：至少一条有效形态学条目 */
  confirm: [payload: TumorMorphPickPayload[]];
}>();

const keyword = ref('');
const pageNo = ref(1);
const pageSize = ref(10);
const total = ref(0);
const tableLoading = ref(false);
const records = ref<TumorMorphRow[]>([]);
const selectedRows = ref<TumorMorphRow[]>([]);
const catalogTableRef = ref<{
  clearSelection: () => void;
  toggleRowSelection: (row: unknown, selected?: boolean) => void;
} | null>(null);

/**
 * 目录项 → 表格行。
 *
 * @param item 诊断目录 API 行
 */
function mapRow(item: DiagnosisCatalogItem): TumorMorphRow {
  const code = String(item.conditionCode ?? '').trim();
  return {
    id: preserveApiIdForRequest(item.id) || code,
    code,
    name: String(item.name ?? '').trim(),
    ybNo: String(item.ybNo ?? '').trim(),
    pyStr: String(item.pyStr ?? '').trim(),
  };
}

/** 拉取一页肿瘤形态学目录 */
async function loadPage() {
  tableLoading.value = true;
  try {
    const response = await pageDiagnosisCatalogApi({
      pageNo: pageNo.value,
      pageSize: pageSize.value,
      keyword: keyword.value.trim() || undefined,
      sourceEnum: SOURCE_TUMOR_MORPH,
    });
    const parsed = parsePagedRowsFromApiData<DiagnosisCatalogItem>(response.data);
    records.value = (parsed.content ?? []).map((item) => mapRow(item));
    total.value = parsed.totalCount;
    selectedRows.value = [];
  } finally {
    tableLoading.value = false;
    await nextTick();
    catalogTableRef.value?.clearSelection();
  }
}

function closeDialog() {
  emit('update:modelValue', false);
}

function onDialogModelValue(value: unknown) {
  emit('update:modelValue', Boolean(value));
}

/** 打开时重置并加载 */
function onDialogOpen() {
  keyword.value = '';
  pageNo.value = 1;
  selectedRows.value = [];
  void loadPage();
}

function handleSearch() {
  pageNo.value = 1;
  void loadPage();
}

function handlePageChange(p: number) {
  pageNo.value = p;
  void loadPage();
}

/**
 * 表格多选变更：同步已勾选行。
 *
 * @param rows 当前勾选
 */
function handleSelectionChange(rows: TumorMorphRow[]) {
  selectedRows.value = rows ?? [];
}

/**
 * 单击行任意位置：切换勾选（不必点复选框）。
 * 点在复选框上时跳过，避免与原生勾选二次 toggle。
 *
 * @param row 点击行
 * @param _column 列（未用）
 * @param event 原生事件
 */
function handleRowClick(row: TumorMorphRow, _column: unknown, event: Event) {
  if (!row) {
    return;
  }
  const target = event?.target as HTMLElement | undefined;
  // 复选框列已自行切换选中态
  if (target?.closest?.('.el-checkbox')) {
    return;
  }
  const already = selectedRows.value.some((r) => r.id === row.id);
  // 已选则取消，未选则勾上
  catalogTableRef.value?.toggleRowSelection(row, !already);
}

/**
 * 双击一行：仅确认该条（覆盖当前勾选意图，便于快速单选）。
 *
 * @param row 双击行
 */
function handleRowDblclick(row: TumorMorphRow) {
  selectedRows.value = [row];
  void handleConfirm();
}

/** 确认回填多选结果 */
function handleConfirm() {
  const picks = selectedRows.value
    .filter((row) => row && (row.code || row.name))
    .map((row) => ({
      code: row.code,
      name: row.name,
      id: row.id || undefined,
      ybNo: row.ybNo || undefined,
    }));
  // 未选有效行：提示后中止
  if (picks.length === 0) {
    ElMessage.warning('请先点选上方列表中的形态学条目（可多选）');
    return;
  }
  emit('confirm', picks);
  closeDialog();
}

watch(
  () => props.modelValue,
  (open) => {
    // 关闭弹窗：清空勾选，避免下次打开残留
    if (!open) {
      selectedRows.value = [];
    }
  },
);
</script>

<template>
  <ElDialog
    :model-value="modelValue"
    title="选择病理诊断（可多选）"
    width="920px"
    append-to-body
    @update:model-value="onDialogModelValue"
    @open="onDialogOpen"
  >
    <div class="dx-picker-dialog diagnosis-dialog flex flex-col gap-3">
      <div class="dx-picker-dialog__search search-row flex flex-nowrap items-center gap-2">
        <div class="dx-picker-dialog__search-input search-input-wrap w-0 min-w-0 flex-1">
          <ElInput
            v-model="keyword"
            class="w-full"
            placeholder="形态学编码 / 名称 / 拼音"
            clearable
            @keyup.enter="handleSearch"
          />
        </div>
        <ElButton
          class="dx-picker-dialog__search-btn search-btn shrink-0"
          type="primary"
          :loading="tableLoading"
          @click="handleSearch"
        >
          查询
        </ElButton>
      </div>

      <div class="dx-picker-dialog__table-wrap table-wrap">
        <ElTable
          ref="catalogTableRef"
          v-loading="tableLoading"
          :data="records"
          row-key="id"
          border
          height="320"
          @selection-change="handleSelectionChange"
          @row-click="handleRowClick"
          @row-dblclick="handleRowDblclick"
        >
          <ElTableColumn type="selection" width="48" align="center" />
          <ElTableColumn prop="code" label="形态学编码" width="160" />
          <ElTableColumn prop="name" label="肿瘤/形态学名称" min-width="240" />
          <ElTableColumn prop="ybNo" label="医保码" width="140" />
          <ElTableColumn prop="pyStr" label="拼音" width="100" />
        </ElTable>
      </div>

      <div class="dx-picker-dialog__form-row form-row flex items-center gap-2">
        <span class="dx-picker-dialog__label label w-[70px] shrink-0 text-right">已选</span>
        <ElInput
          class="min-w-0 flex-1"
          readonly
          :model-value="
            selectedRows.length
              ? selectedRows.map((r) => r.name).filter(Boolean).join('，')
              : ''
          "
          placeholder="点击行即可选中（可多选）；双击单行直接确认"
        />
      </div>

      <div class="flex justify-end">
        <ElPagination
          layout="prev, pager, next, total"
          :page-size="pageSize"
          :current-page="pageNo"
          :total="Number(total) || 0"
          @current-change="handlePageChange"
        />
      </div>
    </div>

    <template #footer>
      <div class="dialog-footer flex justify-end gap-2">
        <ElButton @click="closeDialog">取消</ElButton>
        <ElButton type="primary" :disabled="selectedRows.length === 0" @click="handleConfirm">
          确定（{{ selectedRows.length }}）
        </ElButton>
      </div>
    </template>
  </ElDialog>
</template>
