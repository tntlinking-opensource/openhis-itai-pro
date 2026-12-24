<script setup lang="ts">
import type { VNode } from 'vue';

import { Comment, Fragment, Text, computed, useSlots } from 'vue';

import { ElForm } from 'element-plus';

defineOptions({ name: 'ReportQueryBar', inheritAttrs: false });

interface Props {
  /** ElForm model，用于查询区双向绑定。 */
  model: Record<string, unknown>;
  labelWidth?: string;
  /** 每行最多格数（默认 5；宽日期占 2 格，沉 fields 末尾） */
  fieldsPerRow?: number;
}

const props = withDefaults(defineProps<Props>(), {
  labelWidth: '88px',
  fieldsPerRow: 5,
});

const slots = useSlots();

/** 展平 fields 插槽，去掉注释/空白文本。 */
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

/** 递归检测节点树是否含 daterange / datetimerange。 */
function vnodeTreeHasDateRange(node: unknown): boolean {
  if (!node || typeof node !== 'object') {
    return false;
  }
  const vnode = node as VNode;
  const props = (vnode.props ?? {}) as Record<string, unknown>;
  const type = props.type;
  if (type === 'daterange' || type === 'datetimerange') {
    return true;
  }
  const cls = props.class;
  const classText = Array.isArray(cls)
    ? cls.join(' ')
    : typeof cls === 'object' && cls
      ? Object.keys(cls as Record<string, unknown>).join(' ')
      : String(cls ?? '');
  if (
    classText.includes('daterange') ||
    classText.includes('datetimerange') ||
    classText.includes('query-control--daterange') ||
    classText.includes('query-control--datetimerange')
  ) {
    return true;
  }

  const children = vnode.children;
  if (Array.isArray(children)) {
    return children.some((child) => vnodeTreeHasDateRange(child));
  }
  if (children && typeof children === 'object') {
    for (const value of Object.values(children as Record<string, unknown>)) {
      if (typeof value === 'function') {
        try {
          const rendered = (value as () => unknown)();
          if (Array.isArray(rendered) && rendered.some((child) => vnodeTreeHasDateRange(child))) {
            return true;
          }
          if (vnodeTreeHasDateRange(rendered)) {
            return true;
          }
        } catch {
          // slot 渲染失败时忽略
        }
      } else if (Array.isArray(value) && value.some((child) => vnodeTreeHasDateRange(child))) {
        return true;
      } else if (vnodeTreeHasDateRange(value)) {
        return true;
      }
    }
  }
  return false;
}

/** 宽日期占 2 格，其余占 1 格。 */
function fieldSlotWeight(node: VNode): number {
  return vnodeTreeHasDateRange(node) ? 2 : 1;
}

/** 按格宽贪婪装箱。 */
function packByWeight(fields: VNode[], perRow: number): VNode[][] {
  const rows: VNode[][] = [];
  let current: VNode[] = [];
  let used = 0;
  for (const field of fields) {
    const weight = Math.min(perRow, fieldSlotWeight(field));
    if (current.length > 0 && used + weight > perRow) {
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
 * 末尾连续宽日期整块沉底；宽日期应放在 fields 列表末尾。
 */
const fieldRows = computed(() => {
  const fields = flattenSlotNodes(slots.fields?.());
  const perRow = Math.max(1, props.fieldsPerRow);
  if (fields.length === 0) {
    return [[]];
  }

  let split = fields.length;
  while (split > 0 && fieldSlotWeight(fields[split - 1]!) === 2) {
    split -= 1;
  }
  const head = fields.slice(0, split);
  const trailingWides = fields.slice(split);

  const rows = packByWeight(head, perRow);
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
    if (lastUsed + wideWeight <= perRow) {
      last.push(...trailingWides);
      return rows;
    }
  }
  rows.push(...packByWeight(trailingWides, perRow));
  return rows.length > 0 ? rows : [[]];
});
</script>

<template>
  <div class="report-list-page__query-bar" v-bind="$attrs">
    <ElForm :model="model" :label-width="labelWidth" class="report-list-page__query-form">
      <div
        v-for="(row, rowIndex) in fieldRows"
        :key="rowIndex"
        class="report-list-page__query-row"
      >
        <component :is="field" v-for="(field, fieldIndex) in row" :key="fieldIndex" />
        <div
          v-if="rowIndex === fieldRows.length - 1"
          class="report-list-page__query-actions"
        >
          <slot name="actions" />
        </div>
      </div>
    </ElForm>
  </div>
</template>

<style lang="scss">
@use '../report-list-page.scss';
</style>
