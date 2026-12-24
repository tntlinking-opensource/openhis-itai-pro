<script setup lang="ts">
import type { AdviceImportItem } from './format-advice-import-text';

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

import { httpListDoctorStationAdvice } from '#/api/doctor-station/advice.http';
import type { DoctorStationAdviceRowDto } from '#/api/doctor-station/advice.types';
import { httpListInpatientDoctorStationAdvice } from '#/api/inpatient/doctor-station/inpatient-doctor-station-advice.http';
import {
  resolveAdviceStatusTagClassFromCode,
  resolveAdviceStatusTagTypeFromCode,
} from '#/utils/advice/advice-status-display';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';

import { buildAdviceImportItems, formatAdviceImportText } from './format-advice-import-text';

defineOptions({ name: 'EmrImportAdviceDialog' });

const props = withDefaults(
  defineProps<{
    encounterId?: string;
    patientId?: string;
    /** outpatient | inpatient */
    stationScope?: 'inpatient' | 'outpatient';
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
const items = ref<AdviceImportItem[]>([]);
const checkedKeys = ref<string[]>([]);
const keyword = ref('');

const filteredItems = computed(() => {
  const key = keyword.value.trim().toLowerCase();
  if (!key) return items.value;
  return items.value.filter((item) => {
    const blob = `${item.title} ${item.subtitle} ${item.statusText}`.toLowerCase();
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
    // 医嘱 list 走 PagedResult.content（与医嘱 Tab 同源）；勿读已废弃的 rows
    const res =
      props.stationScope === 'inpatient'
        ? await httpListInpatientDoctorStationAdvice({ encounterId, patientId })
        : await httpListDoctorStationAdvice({ encounterId, patientId });
    const { content: rows } = parsePagedRowsFromApiData<DoctorStationAdviceRowDto>(res);
    items.value = buildAdviceImportItems(rows);
    checkedKeys.value = items.value.filter((i) => i.defaultChecked).map((i) => i.key);
    if (items.value.length === 0) {
      ElMessage.info('暂无医嘱');
    }
  } catch {
    items.value = [];
    checkedKeys.value = [];
    ElMessage.error('加载医嘱列表失败');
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

function statusTagType(
  status: string,
): 'danger' | 'info' | 'primary' | 'success' | 'warning' | undefined {
  return resolveAdviceStatusTagTypeFromCode(status);
}

function statusTagClass(status: string): string | undefined {
  return resolveAdviceStatusTagClassFromCode(status);
}

function handleInsert() {
  const selected = items.value.filter((i) => checkedKeys.value.includes(i.key));
  if (selected.length === 0) {
    ElMessage.warning('请至少勾选一条医嘱');
    return;
  }
  const text = formatAdviceImportText(selected);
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
    title="带入医嘱"
    width="920px"
    align-center
    destroy-on-close
    append-to-body
    :close-on-click-modal="false"
  >
    <div v-loading="loading" class="emr-import-adv">
      <div class="emr-import-adv__toolbar">
        <ElCheckbox
          v-model="allChecked"
          :indeterminate="indeterminate"
          :disabled="filteredItems.length === 0"
        >
          全选
        </ElCheckbox>
        <span class="emr-import-adv__hint">默认含草稿与申请单；已停默认不勾选</span>
        <ElInput
          v-model="keyword"
          clearable
          size="default"
          placeholder="筛选药名 / 项目 / 状态"
          class="emr-import-adv__search"
        />
        <span class="emr-import-adv__stats">
          已选 {{ selectedCount }} / {{ items.length }}
        </span>
      </div>

      <div class="emr-import-adv__list-wrap">
        <ElScrollbar height="100%">
        <div v-if="items.length === 0 && !loading" class="emr-import-adv__empty">
          <ElEmpty description="暂无医嘱" :image-size="64" />
        </div>
        <div
          v-else-if="filteredItems.length === 0 && !loading"
          class="emr-import-adv__empty"
        >
          <ElEmpty description="无匹配医嘱" :image-size="56" />
        </div>
        <div
          v-else
          class="emr-import-adv__grid"
          :class="{ 'is-single': filteredItems.length === 1 }"
        >
          <button
            v-for="item in filteredItems"
            :key="item.key"
            type="button"
            class="emr-import-adv__row"
            :class="{ 'is-checked': isChecked(item.key) }"
            @click="toggleKey(item.key)"
          >
            <ElCheckbox :model-value="isChecked(item.key)" class="emr-import-adv__check" />
            <div class="emr-import-adv__body">
              <div class="emr-import-adv__line1">
                <ElTag
                  size="small"
                  :type="statusTagType(item.statusEnum)"
                  :class="statusTagClass(item.statusEnum)"
                  effect="plain"
                >
                  {{ item.statusText }}
                </ElTag>
                <span class="emr-import-adv__title">{{ item.title }}</span>
              </div>
              <div v-if="item.subtitle" class="emr-import-adv__sub">{{ item.subtitle }}</div>
            </div>
          </button>
        </div>
        </ElScrollbar>
      </div>
    </div>
    <template #footer>
      <span class="emr-import-adv__footer-hint">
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
.emr-import-adv__toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  margin-bottom: 8px;
}

.emr-import-adv__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.emr-import-adv__search {
  width: 200px;
  margin-left: auto;
}

.emr-import-adv__stats {
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.emr-import-adv__list-wrap {
  height: 400px;
  min-height: 400px;
}

.emr-import-adv__empty {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 360px;
  padding: 24px 0;
}

.emr-import-adv__grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;

  &.is-single {
    grid-template-columns: 1fr;
  }
}

.emr-import-adv__row {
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

.emr-import-adv__check {
  flex-shrink: 0;
  height: 20px;
  margin-top: 1px;
  pointer-events: none;
}

.emr-import-adv__body {
  flex: 1;
  min-width: 0;
}

.emr-import-adv__line1 {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.emr-import-adv__title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  line-height: 20px;
  color: var(--el-text-color-primary);
}

.emr-import-adv__sub {
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
  line-height: 18px;
  color: var(--el-text-color-regular);
}

.emr-import-adv__footer-hint {
  float: left;
  margin-right: 12px;
  font-size: 12px;
  line-height: 32px;
  color: var(--el-text-color-regular);
}
</style>
