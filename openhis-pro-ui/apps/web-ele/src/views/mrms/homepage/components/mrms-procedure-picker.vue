<script setup lang="ts">
/**
 * 病案首页手术操作选码弹窗（ICD-9-CM-3 / 国临手术 3.0）。
 * 优先 mrmsCaseRecordCoding/searchIcd9Cm3；若空则回落医生站术式分页。
 * 交互与病理/门急诊选码一致（ElDialog + 检索表），不用 SelectTable。
 */
import type { IcdItemDto } from '#/api/mrms/types';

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

import { httpSearchClinicalProcV3 } from '#/api/inpatient/doctor-station/inpatient-doctor-station-surgery-anesth.http';
import { searchIcd9Cm3Api } from '#/api/mrms/case-record-coding';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

/** 与诊断选码弹窗同套外挂布局 */
import '#/components/doctor-station/diagnosis/components/diagnosis-picker-dialog.css';

defineOptions({ name: 'MrmsProcedurePicker' });

export interface ProcedurePickPayload {
  code: string;
  name: string;
  id?: string;
  ybNo?: string;
}

/** 列表行 */
interface ProcedureCatalogRow {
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
  confirm: [payload: ProcedurePickPayload];
}>();

const keyword = ref('');
const pageNo = ref(1);
const pageSize = ref(10);
const total = ref(0);
const tableLoading = ref(false);
const records = ref<ProcedureCatalogRow[]>([]);
const selectedRow = ref<null | ProcedureCatalogRow>(null);
const catalogTableRef = ref<{ setCurrentRow: (row?: unknown) => void } | null>(null);

/**
 * 将选码行规范为表格行。
 *
 * @param item ICD / 术式命中
 */
function mapPickRow(item: {
  id?: string;
  code?: string;
  name?: string;
  ybNo?: string;
  pyStr?: string;
  procedureCode?: string;
}): ProcedureCatalogRow {
  const code = String(item.code ?? item.procedureCode ?? '').trim();
  const id = preserveApiIdForRequest(item.id) || code;
  return {
    id,
    code,
    name: String(item.name ?? '').trim(),
    ybNo: String(item.ybNo ?? '').trim(),
    pyStr: String(item.pyStr ?? '').trim(),
  };
}

/** 拉取一页手术目录 */
async function loadPage() {
  tableLoading.value = true;
  try {
    const keywordText = keyword.value.trim();
    // 1）病案编码接口（新版支持空关键字分页）
    try {
      const res = await searchIcd9Cm3Api({
        keyword: keywordText || undefined,
        pageNo: pageNo.value,
        pageSize: pageSize.value,
      });
      const raw = res as IcdItemDto[] | { items?: IcdItemDto[]; totalCount?: number };
      const list = Array.isArray(raw)
        ? raw
        : Array.isArray(raw?.items)
          ? raw.items
          : [];
      const content = list.map((item) => mapPickRow(item));
      const totalCount = Array.isArray(raw)
        ? content.length
        : (raw?.totalCount ?? content.length);
      if (content.length > 0 || totalCount > 0) {
        records.value = content;
        total.value = totalCount;
        selectedRow.value = null;
        return;
      }
    } catch {
      // 编码接口失败时继续回落医生站术式检索
    }

    // 2）回落：医生站术式分页（空关键字可浏览，与手术开立同目录）
    const fallback = await httpSearchClinicalProcV3({
      keyword: keywordText || undefined,
      pageNo: pageNo.value,
      pageSize: pageSize.value,
    });
    records.value = (fallback.items ?? []).map((item) =>
      mapPickRow({
        id: preserveApiIdForRequest(item.id) ?? undefined,
        procedureCode: item.procedureCode,
        name: item.name,
        ybNo: item.ybNo,
        pyStr: item.pyStr,
      }),
    );
    total.value = fallback.totalCount ?? records.value.length;
    selectedRow.value = null;
  } finally {
    tableLoading.value = false;
    await nextTick();
    catalogTableRef.value?.setCurrentRow();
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
  selectedRow.value = null;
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

function handleCurrentChange(row: null | ProcedureCatalogRow) {
  selectedRow.value = row;
}

function handleRowClick(row: ProcedureCatalogRow) {
  selectedRow.value = row;
  catalogTableRef.value?.setCurrentRow(row);
}

/** 双击即确认 */
function handleRowDblclick(row: ProcedureCatalogRow) {
  selectedRow.value = row;
  void handleConfirm();
}

/** 确认回填 */
function handleConfirm() {
  const row = selectedRow.value;
  if (!row || (!row.code && !row.name)) {
    ElMessage.warning('请先在上方列表中选择手术操作');
    return;
  }
  emit('confirm', {
    code: row.code,
    name: row.name,
    id: row.id || undefined,
    ybNo: row.ybNo || undefined,
  });
  closeDialog();
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open) {
      selectedRow.value = null;
    }
  },
);
</script>

<template>
  <ElDialog
    :model-value="modelValue"
    title="选择手术操作"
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
            placeholder="国临码 / 名称 / 拼音"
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
          highlight-current-row
          @current-change="handleCurrentChange"
          @row-click="handleRowClick"
          @row-dblclick="handleRowDblclick"
        >
          <ElTableColumn prop="code" label="国临码" width="160" />
          <ElTableColumn prop="name" label="手术操作名称" min-width="240" />
          <ElTableColumn prop="ybNo" label="医保码" width="140" />
          <ElTableColumn prop="pyStr" label="拼音" width="100" />
        </ElTable>
      </div>

      <div class="dx-picker-dialog__form-row form-row flex items-center gap-2">
        <span class="dx-picker-dialog__label label w-[70px] shrink-0 text-right">选择结果</span>
        <ElInput
          class="min-w-0 flex-1"
          readonly
          :model-value="selectedRow?.name || ''"
          placeholder="请先在上方列表中选择"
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
        <ElButton type="primary" :disabled="!selectedRow" @click="handleConfirm">确定</ElButton>
      </div>
    </template>
  </ElDialog>
</template>
