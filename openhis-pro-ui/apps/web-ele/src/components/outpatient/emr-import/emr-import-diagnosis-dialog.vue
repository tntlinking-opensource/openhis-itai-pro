<script setup lang="ts">
import type { DiagnosisImportItem } from './format-diagnosis-import-text';

import { computed, ref, watch } from 'vue';

import {
  ElButton,
  ElCheckbox,
  ElDialog,
  ElEmpty,
  ElInput,
  ElMessage,
  ElScrollbar,
  ElTag,
} from 'element-plus';

import {
  fetchEncounterDiagnosisTabData,
  type DoctorStationDiagnosisScope,
} from '#/components/doctor-station/diagnosis/services/encounter-diagnosis.service';

import {
  buildDiagnosisImportItems,
  formatDiagnosisImportText,
} from './format-diagnosis-import-text';

defineOptions({ name: 'EmrImportDiagnosisDialog' });

const props = withDefaults(
  defineProps<{
    encounterId?: string;
    patientId?: string;
    /** outpatient | inpatient */
    stationScope?: DoctorStationDiagnosisScope;
  }>(),
  {
    encounterId: '',
    patientId: '',
    stationScope: 'outpatient',
  },
);

const emit = defineEmits<{
  insert: [text: string];
}>();

const open = defineModel<boolean>('open', { default: false });

const loading = ref(false);
const items = ref<DiagnosisImportItem[]>([]);
const checkedKeys = ref<string[]>([]);
const keyword = ref('');

const filteredItems = computed(() => {
  const key = keyword.value.trim().toLowerCase();
  if (!key) return items.value;
  return items.value.filter((item) => {
    const blob = [
      item.title,
      item.code,
      item.kind === 'TCM' ? '中医' : '西医',
      item.iptDiseaseTypeText,
      item.diagnosisDesc,
      item.mainDiagnosis ? '主诊' : '',
    ]
      .filter(Boolean)
      .join(' ')
      .toLowerCase();
    return blob.includes(key);
  });
});

const selectedCount = computed(() => checkedKeys.value.length);

const allChecked = computed({
  get: () =>
    filteredItems.value.length > 0 &&
    filteredItems.value.every((i) => checkedKeys.value.includes(i.key)),
  set: (v: boolean) => {
    const keys = filteredItems.value.map((i) => i.key);
    if (v) {
      const set = new Set(checkedKeys.value);
      keys.forEach((k) => set.add(k));
      checkedKeys.value = [...set];
      return;
    }
    const drop = new Set(keys);
    checkedKeys.value = checkedKeys.value.filter((k) => !drop.has(k));
  },
});

const indeterminate = computed(() => {
  const n = filteredItems.value.filter((i) => checkedKeys.value.includes(i.key)).length;
  return n > 0 && n < filteredItems.value.length;
});

async function loadList() {
  const encounterId = props.encounterId.trim();
  const patientId = props.patientId.trim();
  if (!encounterId || !patientId) {
    items.value = [];
    checkedKeys.value = [];
    return;
  }
  loading.value = true;
  try {
    const data = await fetchEncounterDiagnosisTabData(
      { encounterId, patientId },
      props.stationScope,
    );
    const list = data?.displayDiagnosisList ?? data?.diagnosisList ?? [];
    items.value = buildDiagnosisImportItems(list);
    checkedKeys.value = items.value.map((i) => i.key);
    if (items.value.length === 0) {
      ElMessage.info('暂无诊断，请先在诊断页录入');
    }
  } catch {
    items.value = [];
    checkedKeys.value = [];
    ElMessage.error('加载诊断列表失败');
  } finally {
    loading.value = false;
  }
}

watch(open, (v) => {
  if (v) {
    keyword.value = '';
    void loadList();
  }
});

function isChecked(key: string) {
  return checkedKeys.value.includes(key);
}

function toggleKey(key: string) {
  if (isChecked(key)) {
    checkedKeys.value = checkedKeys.value.filter((k) => k !== key);
    return;
  }
  checkedKeys.value = [...checkedKeys.value, key];
}

function handleInsert() {
  const selected = items.value.filter((i) => checkedKeys.value.includes(i.key));
  if (selected.length === 0) {
    ElMessage.warning('请至少勾选一条诊断');
    return;
  }
  const text = formatDiagnosisImportText(selected);
  if (!text) {
    ElMessage.warning('没有可插入的内容');
    return;
  }
  emit('insert', text);
  open.value = false;
}
</script>

<template>
  <ElDialog
    v-model="open"
    title="插入诊断"
    width="920px"
    align-center
    destroy-on-close
    append-to-body
    :close-on-click-modal="false"
  >
    <div v-loading="loading" class="emr-import-dx">
      <div class="emr-import-dx__toolbar">
        <ElCheckbox
          v-model="allChecked"
          :indeterminate="indeterminate"
          :disabled="filteredItems.length === 0"
        >
          全选
        </ElCheckbox>
        <ElInput
          v-model="keyword"
          clearable
          placeholder="筛选编码 / 诊断名"
          class="emr-import-dx__search"
        />
        <span class="emr-import-dx__stats">
          已选 {{ selectedCount }} / {{ items.length }}
        </span>
      </div>

      <div class="emr-import-dx__list-wrap">
        <ElScrollbar height="100%">
        <div v-if="items.length === 0 && !loading" class="emr-import-dx__empty">
          <ElEmpty description="暂无诊断，请先在诊断页录入" :image-size="64" />
        </div>
        <div
          v-else-if="filteredItems.length === 0 && !loading"
          class="emr-import-dx__empty"
        >
          <ElEmpty description="无匹配诊断" :image-size="56" />
        </div>
        <div
          v-else
          class="emr-import-dx__grid"
          :class="{ 'is-single': filteredItems.length === 1 }"
        >
          <button
            v-for="item in filteredItems"
            :key="item.key"
            type="button"
            class="emr-import-dx__row"
            :class="{ 'is-checked': isChecked(item.key) }"
            @click="toggleKey(item.key)"
          >
            <ElCheckbox :model-value="isChecked(item.key)" class="emr-import-dx__check" />
            <div class="emr-import-dx__body">
              <div class="emr-import-dx__line1">
                <ElTag
                  size="small"
                  :type="item.kind === 'TCM' ? 'success' : 'primary'"
                  effect="plain"
                >
                  {{ item.kind === 'TCM' ? '中医' : '西医' }}
                </ElTag>
                <span class="emr-import-dx__title">{{ item.title }}</span>
                <ElTag v-if="item.mainDiagnosis" size="small" type="danger" effect="plain">
                  主诊
                </ElTag>
              </div>
              <div
                v-if="item.code || item.iptDiseaseTypeText"
                class="emr-import-dx__sub"
              >
                <span v-if="item.code" class="emr-import-dx__code">{{ item.code }}</span>
                <span v-if="item.iptDiseaseTypeText" class="emr-import-dx__type">
                  {{ item.iptDiseaseTypeText }}
                </span>
              </div>
            </div>
          </button>
        </div>
        </ElScrollbar>
      </div>
    </div>
    <template #footer>
      <span class="emr-import-dx__footer-hint">
        {{ selectedCount > 0 ? `将插入 ${selectedCount} 条` : '' }}
      </span>
      <ElButton @click="open = false">取消</ElButton>
      <ElButton type="primary" :disabled="selectedCount === 0" @click="handleInsert">
        插入到光标{{ selectedCount > 0 ? `（${selectedCount}）` : '' }}
      </ElButton>
    </template>
  </ElDialog>
</template>

<style scoped lang="scss">
.emr-import-dx__toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  margin-bottom: 8px;
}

.emr-import-dx__search {
  width: 200px;
  margin-left: auto;
}

.emr-import-dx__stats {
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.emr-import-dx__list-wrap {
  height: 360px;
  min-height: 360px;
}

.emr-import-dx__empty {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 320px;
  padding: 24px 0;
}

.emr-import-dx__grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;

  &.is-single {
    grid-template-columns: 1fr;
  }
}

.emr-import-dx__row {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin: 0;
  padding: 8px 10px;
  text-align: left;
  cursor: pointer;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  transition: background 0.12s ease, border-color 0.12s ease;

  &:hover {
    background: var(--el-fill-color-light);
    border-color: var(--el-border-color-darker);
  }

  &.is-checked {
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-5);
  }
}

.emr-import-dx__check {
  flex-shrink: 0;
  height: 20px;
  margin-top: 1px;
  pointer-events: none;
}

.emr-import-dx__body {
  flex: 1;
  min-width: 0;
}

.emr-import-dx__line1 {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.emr-import-dx__title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  line-height: 20px;
  color: var(--el-text-color-primary);
}

.emr-import-dx__sub {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 10px;
  margin-top: 2px;
  font-size: 12px;
  line-height: 18px;
  color: var(--el-text-color-regular);
}

.emr-import-dx__code {
  font-family: ui-monospace, Consolas, monospace;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.emr-import-dx__type {
  color: var(--el-text-color-regular);
}

.emr-import-dx__footer-hint {
  float: left;
  margin-right: 12px;
  font-size: 12px;
  line-height: 32px;
  color: var(--el-text-color-regular);
}
</style>
