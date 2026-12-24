<script lang="ts" setup>
import type { VNode } from 'vue';

import { Comment, Fragment, Text, computed, useSlots } from 'vue';

import { ElButton } from 'element-plus';

defineOptions({ name: 'L2QueryBar' });

interface Props {
  /** 搜索按钮 loading */
  searching?: boolean;
}

withDefaults(defineProps<Props>(), {
  searching: false,
});

const emit = defineEmits<{
  search: [];
  reset: [];
}>();

/** 每行最多「格」数；wide 日期占 2 格（08 §5） */
const SLOTS_PER_ROW = 5;

const slots = useSlots();

/** 展平默认插槽，去掉注释/空白文本 */
function flattenSlotNodes(nodes: VNode[] | undefined): VNode[] {
  if (!nodes?.length) {
    return [];
  }
  const result: VNode[] = [];
  for (const node of nodes) {
    if (node.type === Comment) {
      continue;
    }
    if (node.type === Text) {
      continue;
    }
    if (node.type === Fragment && Array.isArray(node.children)) {
      result.push(...flattenSlotNodes(node.children as VNode[]));
      continue;
    }
    result.push(node);
  }
  return result;
}

/** wide 字段占 2 格，其余占 1 格 */
function fieldSlotWeight(node: VNode): number {
  const props = (node.props ?? {}) as Record<string, unknown>;
  if (props.wide === true || props.wide === '') {
    return 2;
  }
  return 1;
}

/** 按格宽贪婪装箱。 */
function packByWeight(fields: VNode[]): VNode[][] {
  const rows: VNode[][] = [];
  let current: VNode[] = [];
  let used = 0;
  for (const field of fields) {
    const weight = Math.min(SLOTS_PER_ROW, fieldSlotWeight(field));
    if (current.length > 0 && used + weight > SLOTS_PER_ROW) {
      rows.push(current);
      current = [];
      used = 0;
    }
    current.push(field);
    used += weight;
  }
  if (current.length > 0) {
    rows.push(current);
  }
  return rows;
}

/**
 * 按格宽装箱分行；搜索/重置钉在最后一行右侧。
 * 末尾连续 wide 整块优先沉底（两段日期不被拆开）；宽日期应放 fields 列表末尾。
 */
const fieldRows = computed(() => {
  const fields = flattenSlotNodes(slots.default?.());
  if (fields.length === 0) {
    return [[]];
  }

  let split = fields.length;
  while (split > 0 && fieldSlotWeight(fields[split - 1]!) === 2) {
    split -= 1;
  }
  const head = fields.slice(0, split);
  const trailingWides = fields.slice(split);

  const rows = packByWeight(head);
  if (trailingWides.length === 0) {
    return rows.length > 0 ? rows : [[]];
  }

  const wideWeight = trailingWides.reduce(
    (sum, field) => sum + fieldSlotWeight(field),
    0,
  );
  const last = rows[rows.length - 1];
  if (last) {
    const lastUsed = last.reduce((sum, field) => sum + fieldSlotWeight(field), 0);
    if (lastUsed + wideWeight <= SLOTS_PER_ROW) {
      last.push(...trailingWides);
      return rows;
    }
  }
  rows.push(...packByWeight(trailingWides));
  return rows.length > 0 ? rows : [[]];
});

/** 点击查询 */
function handleSearch() {
  emit('search');
}

/** 点击重置 */
function handleReset() {
  emit('reset');
}
</script>

<template>
  <div class="l2-query-bar">
    <div
      v-for="(row, rowIndex) in fieldRows"
      :key="rowIndex"
      class="l2-query-bar__row"
    >
      <component :is="field" v-for="(field, fieldIndex) in row" :key="fieldIndex" />
      <div
        v-if="rowIndex === fieldRows.length - 1"
        class="l2-query-bar__actions"
      >
        <ElButton type="primary" :loading="searching" @click="handleSearch">搜索</ElButton>
        <ElButton @click="handleReset">重置</ElButton>
      </div>
    </div>
  </div>
</template>

<style scoped>
.l2-query-bar {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.l2-query-bar__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  /* 行内 gap 与 §5.2 / 宽日期公式一致，禁止 12 导致两格对不齐 */
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.l2-query-bar__actions {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}
</style>
