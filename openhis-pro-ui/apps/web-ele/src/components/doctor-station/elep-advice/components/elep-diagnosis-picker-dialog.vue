<script setup lang="ts">
import type { EncounterDiagnosisRowDto } from '#/api/doctor-station/diagnosis.types';
import type { ElepCatalogItemDto } from '#/api/doctor-station/elep-catalog.types';

import { computed, ref, watch } from 'vue';

import {
  ElButton,
  ElDialog,
  ElEmpty,
  ElInput,
  ElMessage,
  ElPagination,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { createDoctorStationDiagnosisHttpClient } from '#/api/doctor-station/diagnosis-api-client';
import { httpSearchElepDiagnosisCatalog } from '#/api/doctor-station/elep-catalog.http';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

import {
  listElepEncounterDiagnosisCandidates,
  toElepCatalogItemFromEncounter,
  type ElepEncounterDiagnosisCandidate,
} from '../services/elep-encounter-diagnosis.service';

defineOptions({ name: 'ElepDiagnosisPickerDialog' });

const props = withDefaults(
  defineProps<{
    encounterId?: string;
    modelValue: boolean;
    patientId?: string;
    /** 弹窗用途文案：诊断 / 病种 */
    purpose?: 'diagnosis' | 'disease';
  }>(),
  {
    encounterId: '',
    patientId: '',
    purpose: 'diagnosis',
  },
);

const emit = defineEmits<{
  select: [item: ElepCatalogItemDto];
  'update:modelValue': [value: boolean];
}>();

const diagnosisHttp = createDoctorStationDiagnosisHttpClient('/doctorStationDiagnosis');

const encounterLoading = ref(false);
const encounterCandidates = ref<ElepEncounterDiagnosisCandidate[]>([]);

const keyword = ref('');
const pageNo = ref(1);
const pageSize = ref(10);
const total = ref(0);
const catalogLoading = ref(false);
const catalogRows = ref<ElepCatalogItemDto[]>([]);
const selectedCatalog = ref<ElepCatalogItemDto | null>(null);

const dialogTitle = computed(() =>
  props.purpose === 'disease' ? '选择慢病病种（医保目录）' : '选择电子处方诊断',
);

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
});

function closeDialog() {
  visible.value = false;
}

async function loadEncounterCandidates() {
  const encounterId = props.encounterId.trim();
  const patientId = props.patientId.trim();
  encounterCandidates.value = [];
  if (!encounterId || !patientId) {
    return;
  }
  encounterLoading.value = true;
  try {
    const res = await diagnosisHttp.httpGetEncounterDiagnosis({
      encounterId: preserveApiIdForRequest(encounterId),
      patientId: preserveApiIdForRequest(patientId),
    });
    const rows: EncounterDiagnosisRowDto[] = res.diagnosisList ?? res.content ?? [];
    encounterCandidates.value = listElepEncounterDiagnosisCandidates(rows);
  } catch {
    encounterCandidates.value = [];
  } finally {
    encounterLoading.value = false;
  }
}

/**
 * 国家医保诊断目录检索；必须有关键字（前后端均禁止空搜）。
 */
async function loadCatalogPage() {
  const trimmed = keyword.value.trim();
  if (!trimmed) {
    catalogRows.value = [];
    total.value = 0;
    selectedCatalog.value = null;
    ElMessage.warning('请输入诊断名称或拼音后再查询');
    return;
  }
  catalogLoading.value = true;
  try {
    const res = await httpSearchElepDiagnosisCatalog({
      keyword: trimmed,
      page: Math.max(pageNo.value - 1, 0),
      pageSize: pageSize.value,
    });
    catalogRows.value = res.items ?? [];
    total.value = Number(res.total ?? 0);
    selectedCatalog.value = null;
  } catch {
    catalogRows.value = [];
    total.value = 0;
  } finally {
    catalogLoading.value = false;
  }
}

function handleSearch() {
  pageNo.value = 1;
  void loadCatalogPage();
}

function handlePageChange(page: number) {
  pageNo.value = page;
  void loadCatalogPage();
}

function handleEncounterPick(candidate: ElepEncounterDiagnosisCandidate) {
  emit('select', toElepCatalogItemFromEncounter(candidate));
  closeDialog();
}

function handleCatalogConfirm(row?: ElepCatalogItemDto | null) {
  const pick = row ?? selectedCatalog.value;
  if (!pick?.hilistCode?.trim()) {
    ElMessage.warning('请先选择一条诊断');
    return;
  }
  emit('select', {
    hilistCode: pick.hilistCode.trim(),
    hilistName: String(pick.hilistName ?? pick.hilistCode).trim(),
  });
  closeDialog();
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open) {
      return;
    }
    keyword.value = '';
    pageNo.value = 1;
    total.value = 0;
    catalogRows.value = [];
    selectedCatalog.value = null;
    void loadEncounterCandidates();
  },
);
</script>

<template>
  <ElDialog
    v-model="visible"
    :title="dialogTitle"
    width="720px"
    append-to-body
    destroy-on-close
    class="elep-diagnosis-picker-dialog"
  >
    <section v-loading="encounterLoading" class="elep-diag-picker__section">
      <div class="elep-diag-picker__section-title">本诊已录诊断（有医保码）</div>
      <div v-if="encounterCandidates.length" class="elep-diag-picker__chips">
        <button
          v-for="item in encounterCandidates"
          :key="`${item.hilistCode}-${item.encounterDiagnosisId ?? item.hilistName}`"
          type="button"
          class="elep-diag-picker__chip"
          @click="handleEncounterPick(item)"
        >
          <span class="elep-diag-picker__chip-name">{{ item.hilistName }}</span>
          <span class="elep-diag-picker__chip-code">{{ item.hilistCode }}</span>
          <ElTag v-if="item.mainDiagnosisFlag" size="small" type="success" effect="plain">
            主诊
          </ElTag>
        </button>
      </div>
      <ElEmpty
        v-else
        :image-size="48"
        description="本诊暂无已对医保码的西医诊断，请先在「诊断录入」保存，或下方检索国家目录"
      />
    </section>

    <section class="elep-diag-picker__section">
      <div class="elep-diag-picker__section-title">国家医保诊断目录</div>
      <div class="elep-diag-picker__search">
        <ElInput
          v-model="keyword"
          clearable
          placeholder="诊断名称 / 拼音（必填）"
          @keyup.enter="handleSearch"
        />
        <ElButton type="primary" :loading="catalogLoading" @click="handleSearch">查询</ElButton>
      </div>
      <ElTable
        v-loading="catalogLoading"
        :data="catalogRows"
        height="280"
        highlight-current-row
        size="small"
        @current-change="(row: ElepCatalogItemDto | undefined) => (selectedCatalog = row ?? null)"
        @row-dblclick="(row: ElepCatalogItemDto) => handleCatalogConfirm(row)"
      >
        <ElTableColumn prop="hilistCode" label="医保码" width="140" show-overflow-tooltip />
        <ElTableColumn prop="hilistName" label="诊断名称" min-width="220" show-overflow-tooltip />
      </ElTable>
      <div class="elep-diag-picker__pager">
        <ElPagination
          background
          layout="total, prev, pager, next"
          :total="total"
          :page-size="pageSize"
          :current-page="pageNo"
          @current-change="handlePageChange"
        />
      </div>
    </section>

    <template #footer>
      <ElButton @click="closeDialog">取消</ElButton>
      <ElButton type="primary" @click="handleCatalogConfirm()">确定</ElButton>
    </template>
  </ElDialog>
</template>

<style scoped>
.elep-diag-picker__section + .elep-diag-picker__section {
  margin-top: 16px;
}

.elep-diag-picker__section-title {
  margin-bottom: 8px;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
}

.elep-diag-picker__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  max-height: 120px;
  overflow: auto;
}

.elep-diag-picker__chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  padding: 6px 10px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  background: var(--el-fill-color-blank);
  cursor: pointer;
  text-align: left;
}

.elep-diag-picker__chip:hover {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.elep-diag-picker__chip-name {
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.elep-diag-picker__chip-code {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  font-family: ui-monospace, monospace;
}

.elep-diag-picker__search {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.elep-diag-picker__pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}
</style>
