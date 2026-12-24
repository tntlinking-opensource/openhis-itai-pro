<script setup lang="ts">
import type { ElepCatalogItemDto } from '#/api/doctor-station/elep-catalog.types';

import { computed, ref, watch } from 'vue';

import {
  ElButton,
  ElDialog,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElPagination,
  ElTable,
  ElTableColumn,
} from 'element-plus';

import { httpSearchElepDrugCatalog } from '#/api/doctor-station/elep-catalog.http';

defineOptions({ name: 'ElepDrugPickerDialog' });

const props = withDefaults(
  defineProps<{
    /** 打开时预填药名关键字（方头快捷输入） */
    initialKeyword?: string;
    modelValue: boolean;
  }>(),
  {
    initialKeyword: '',
  },
);

const emit = defineEmits<{
  select: [item: ElepCatalogItemDto];
  'update:modelValue': [value: boolean];
}>();

const keyword = ref('');
const aprvno = ref('');
const spec = ref('');
const prodentpName = ref('');
const hilistCode = ref('');
const moreOpen = ref(false);

const pageNo = ref(1);
const pageSize = ref(10);
const total = ref(0);
const loading = ref(false);
const rows = ref<ElepCatalogItemDto[]>([]);
const selected = ref<ElepCatalogItemDto | null>(null);
const searched = ref(false);

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
});

function closeDialog() {
  visible.value = false;
}

function hasSearchAnchor(): boolean {
  return Boolean(
    keyword.value.trim() || aprvno.value.trim() || hilistCode.value.trim(),
  );
}

/**
 * 多条件查国家医保药品目录（1312→1301）。
 */
async function loadPage() {
  if (!hasSearchAnchor()) {
    rows.value = [];
    total.value = 0;
    selected.value = null;
    ElMessage.warning('请至少填写药名、批准文号或医保码之一');
    return;
  }
  loading.value = true;
  searched.value = true;
  try {
    const res = await httpSearchElepDrugCatalog({
      keyword: keyword.value.trim() || undefined,
      aprvno: aprvno.value.trim() || undefined,
      spec: spec.value.trim() || undefined,
      prodentpName: prodentpName.value.trim() || undefined,
      hilistCode: hilistCode.value.trim() || undefined,
      page: Math.max(pageNo.value - 1, 0),
      pageSize: pageSize.value,
    });
    rows.value = res.items ?? [];
    total.value = Number(res.total ?? 0);
    selected.value = null;
  } catch {
    rows.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  pageNo.value = 1;
  void loadPage();
}

function handlePageChange(page: number) {
  pageNo.value = page;
  void loadPage();
}

function handleConfirm(row?: ElepCatalogItemDto | null) {
  const pick = row ?? selected.value;
  if (!pick?.hilistCode?.trim()) {
    ElMessage.warning('请先选择一条药品');
    return;
  }
  emit('select', {
    hilistCode: pick.hilistCode.trim(),
    hilistName: String(pick.hilistName ?? pick.hilistCode).trim(),
    spec: pick.spec,
    dosform: pick.dosform,
    aprvno: pick.aprvno,
    prodentpName: pick.prodentpName,
    pinyin: pick.pinyin,
    valiFlag: pick.valiFlag,
    sourceInfno: pick.sourceInfno,
  });
  closeDialog();
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open) {
      return;
    }
    keyword.value = String(props.initialKeyword ?? '').trim();
    aprvno.value = '';
    spec.value = '';
    prodentpName.value = '';
    hilistCode.value = '';
    moreOpen.value = Boolean(keyword.value);
    pageNo.value = 1;
    total.value = 0;
    rows.value = [];
    selected.value = null;
    searched.value = false;
    if (hasSearchAnchor()) {
      void loadPage();
    }
  },
);
</script>

<template>
  <ElDialog
    v-model="visible"
    title="选择电子处方药品"
    width="860px"
    append-to-body
    destroy-on-close
    class="elep-drug-picker-dialog"
  >
    <ElForm class="elep-drug-picker__form" label-width="72px" @submit.prevent="handleSearch">
      <div class="elep-drug-picker__row">
        <ElFormItem label="药名" class="elep-drug-picker__item elep-drug-picker__item--grow">
          <ElInput
            v-model="keyword"
            clearable
            placeholder="药品名称 / 拼音首字母"
            @keyup.enter="handleSearch"
          />
        </ElFormItem>
        <ElButton type="primary" :loading="loading" @click="handleSearch">查询</ElButton>
        <ElButton link type="primary" @click="moreOpen = !moreOpen">
          {{ moreOpen ? '收起条件' : '更多条件' }}
        </ElButton>
      </div>

      <div v-show="moreOpen" class="elep-drug-picker__more">
        <ElFormItem label="批准文号">
          <ElInput
            v-model="aprvno"
            clearable
            placeholder="国药准字等，可单独查"
            @keyup.enter="handleSearch"
          />
        </ElFormItem>
        <ElFormItem label="规格">
          <ElInput v-model="spec" clearable placeholder="如 0.3g" @keyup.enter="handleSearch" />
        </ElFormItem>
        <ElFormItem label="厂家">
          <ElInput
            v-model="prodentpName"
            clearable
            placeholder="生产企业"
            @keyup.enter="handleSearch"
          />
        </ElFormItem>
        <ElFormItem label="医保码">
          <ElInput
            v-model="hilistCode"
            clearable
            placeholder="精确目录编码"
            @keyup.enter="handleSearch"
          />
        </ElFormItem>
      </div>
    </ElForm>

    <ElTable
      v-loading="loading"
      :data="rows"
      height="360"
      highlight-current-row
      size="small"
      @current-change="(row: ElepCatalogItemDto | undefined) => (selected = row ?? null)"
      @row-dblclick="(row: ElepCatalogItemDto) => handleConfirm(row)"
    >
      <ElTableColumn prop="hilistName" label="名称" min-width="160" show-overflow-tooltip />
      <ElTableColumn prop="spec" label="规格" width="100" show-overflow-tooltip />
      <ElTableColumn prop="dosform" label="剂型" width="80" show-overflow-tooltip />
      <ElTableColumn prop="prodentpName" label="厂家" min-width="140" show-overflow-tooltip />
      <ElTableColumn prop="aprvno" label="批准文号" width="140" show-overflow-tooltip />
      <ElTableColumn prop="hilistCode" label="医保码" width="140" show-overflow-tooltip />
      <template #empty>
        <ElEmpty
          :image-size="56"
          :description="
            searched
              ? '无匹配药品。请确认已下载医保 1301/1312 目录，或缩短药名、加文号/规格后再试'
              : '请输入药名、批准文号或医保码后查询'
          "
        />
      </template>
    </ElTable>

    <div class="elep-drug-picker__pager">
      <ElPagination
        background
        layout="total, prev, pager, next"
        :total="total"
        :page-size="pageSize"
        :current-page="pageNo"
        @current-change="handlePageChange"
      />
    </div>

    <template #footer>
      <ElButton @click="closeDialog">取消</ElButton>
      <ElButton type="primary" @click="handleConfirm()">确定加入处方</ElButton>
    </template>
  </ElDialog>
</template>

<style scoped>
.elep-drug-picker__row {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-bottom: 4px;
}

.elep-drug-picker__item--grow {
  flex: 1 1 auto;
  margin-bottom: 0;
  min-width: 0;
}

.elep-drug-picker__more {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 12px;
  margin-bottom: 8px;
}

.elep-drug-picker__pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}
</style>
