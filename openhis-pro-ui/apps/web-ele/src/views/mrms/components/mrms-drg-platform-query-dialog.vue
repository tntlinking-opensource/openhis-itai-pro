<script setup lang="ts">
/**
 * 3604–07 / 4104 平台查询结果弹窗：摘要 + 主列表/3604 两组列表 + 原文折叠。
 */
import type { DrgPlatformQueryResultDto } from '#/chs/api/insurance-drg-group-query';

import { computed, ref, watch } from 'vue';

import {
  ElButton,
  ElCollapse,
  ElCollapseItem,
  ElDialog,
  ElEmpty,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

defineOptions({ name: 'MrmsDrgPlatformQueryDialog' });

interface Props {
  /** 是否显示 */
  modelValue?: boolean;
  /** 弹窗标题（含交易名） */
  title?: string;
  /** 平台查询结果 */
  result?: DrgPlatformQueryResultDto | null;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: false,
  title: '平台查询结果',
  result: null,
});

const emit = defineEmits<{
  'update:modelValue': [value: boolean];
}>();

const rawExpanded = ref<string[]>([]);

/** 弹窗显隐双向绑定 */
const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
});

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      rawExpanded.value = [];
    }
  },
);

/** 主列表行 */
const mainRows = computed(() => props.result?.rows ?? []);

/** 3604 预结算基金分项 */
const fundRows = computed(() => props.result?.preSetlInvyEvtList ?? []);

/** 3604 申请审核意见 */
const opinionRows = computed(() => props.result?.appyChkOpnnEvtList ?? []);

/** 是否 3604 双列表形态 */
const is3604Shape = computed(() => {
  return fundRows.value.length > 0 || opinionRows.value.length > 0;
});

/**
 * 把一行 Map 展成「字段 / 值」两列，便于无固定列时浏览。
 *
 * @param row 平台行
 */
function flattenRow(row: Record<string, unknown>): { key: string; value: string }[] {
  const out: { key: string; value: string }[] = [];
  for (const key of Object.keys(row)) {
    const raw = row[key];
    let value = '';
    if (raw === null || raw === undefined) {
      value = '—';
    } else if (typeof raw === 'object') {
      value = JSON.stringify(raw);
    } else {
      value = String(raw);
    }
    out.push({ key, value });
  }
  return out;
}

/** 关闭弹窗 */
function handleClose() {
  visible.value = false;
}
</script>

<template>
  <ElDialog
    v-model="visible"
    :title="title"
    width="860px"
    destroy-on-close
    append-to-body
    @close="handleClose"
  >
    <template v-if="result">
      <div class="drg-q-summary">
        <ElTag :type="result.success ? 'success' : 'danger'" size="small">
          {{ result.success ? '成功' : '失败' }}
        </ElTag>
        <span class="drg-q-summary__meta">交易 {{ result.infno || '—' }}</span>
        <span v-if="result.errMsg" class="drg-q-summary__err">{{ result.errMsg }}</span>
        <span v-else-if="result.warnMsg" class="drg-q-summary__warn">{{ result.warnMsg }}</span>
      </div>

      <template v-if="is3604Shape">
        <div class="drg-q-section-title">预结算基金分项</div>
        <ElEmpty v-if="fundRows.length === 0" description="无预结算基金分项" :image-size="48" />
        <div v-for="(row, idx) in fundRows" :key="`fund-${idx}`" class="drg-q-card">
          <ElTable :data="flattenRow(row)" size="small" border>
            <ElTableColumn prop="key" label="字段" width="220" />
            <ElTableColumn prop="value" label="值" min-width="240" show-overflow-tooltip />
          </ElTable>
        </div>
        <div class="drg-q-section-title">申请审核意见</div>
        <ElEmpty v-if="opinionRows.length === 0" description="无申请审核意见" :image-size="48" />
        <div v-for="(row, idx) in opinionRows" :key="`op-${idx}`" class="drg-q-card">
          <ElTable :data="flattenRow(row)" size="small" border>
            <ElTableColumn prop="key" label="字段" width="220" />
            <ElTableColumn prop="value" label="值" min-width="240" show-overflow-tooltip />
          </ElTable>
        </div>
      </template>

      <template v-else>
        <div class="drg-q-section-title">查询结果（{{ mainRows.length }} 行）</div>
        <ElEmpty v-if="mainRows.length === 0" description="无平台行数据" :image-size="64" />
        <div v-for="(row, idx) in mainRows" :key="`row-${idx}`" class="drg-q-card">
          <div class="drg-q-card__idx">第 {{ idx + 1 }} 行</div>
          <ElTable :data="flattenRow(row)" size="small" border>
            <ElTableColumn prop="key" label="字段" width="220" />
            <ElTableColumn prop="value" label="值" min-width="240" show-overflow-tooltip />
          </ElTable>
        </div>
      </template>

      <ElCollapse v-model="rawExpanded" class="drg-q-raw">
        <ElCollapseItem title="平台原文 JSON" name="raw">
          <pre class="drg-q-raw__pre">{{ JSON.stringify(result, null, 2) }}</pre>
        </ElCollapseItem>
      </ElCollapse>
    </template>
    <ElEmpty v-else description="暂无结果" />

    <template #footer>
      <ElButton type="primary" @click="handleClose">关闭</ElButton>
    </template>
  </ElDialog>
</template>

<style scoped>
.drg-q-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  color: var(--el-text-color-primary);
}

.drg-q-summary__meta {
  color: var(--el-text-color-regular);
  font-size: 13px;
}

.drg-q-summary__err {
  color: var(--el-color-danger);
  font-size: 13px;
}

.drg-q-summary__warn {
  color: var(--el-color-warning);
  font-size: 13px;
}

.drg-q-section-title {
  margin: 12px 0 8px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.drg-q-card {
  margin-bottom: 12px;
}

.drg-q-card__idx {
  margin-bottom: 4px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.drg-q-raw {
  margin-top: 12px;
}

.drg-q-raw__pre {
  margin: 0;
  max-height: 280px;
  overflow: auto;
  font-size: 12px;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
