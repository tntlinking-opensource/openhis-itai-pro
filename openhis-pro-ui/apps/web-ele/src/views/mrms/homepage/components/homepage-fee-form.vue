<script setup lang="ts">
/**
 * 费用结算：对齐费用清单弹窗两列表格；金额读首页费用快照只读，点「重新统计」才重算。
 */
import type { HomepageFeeItemKey, HomepageFormModel } from '../homepage-form.types';

import { computed } from 'vue';

import { ElFormItem, ElInputNumber, ElTable, ElTableColumn } from 'element-plus';

import { HOMEPAGE_FEE_ITEM_OPTIONS } from '../../mrms.constants';
import { HOMEPAGE_EMPTY_DISPLAY } from '../homepage.constants';

defineOptions({ name: 'HomepageFeeForm' });

interface Props {
  readonly?: boolean;
}

withDefaults(defineProps<Props>(), {
  /** 费用章只读：金额来自快照，不支持手改 */
  readonly: true,
});

const form = defineModel<HomepageFormModel>('modelValue', { required: true });

const emit = defineEmits<{
  dirty: [];
}>();

/** 费用行（大类 + 项目） */
interface FeeRow {
  key: HomepageFeeItemKey;
  category: string;
  label: string;
  /** 同大类首行展示类名 */
  showCategory: boolean;
  /** 同大类连续行数；仅首行有值供合并 */
  categoryRowspan: number;
}

/** 标脏 */
function markDirty() {
  emit('dirty');
}

/** 读取分项金额 */
function feeValue(key: HomepageFeeItemKey): number | undefined {
  return form.value[key];
}

/** 写入分项金额 */
function setFeeValue(key: HomepageFeeItemKey, value: number | undefined) {
  form.value[key] = value;
  markDirty();
}

/**
 * 按大类生成行，并计算费用类型列 rowspan。
 */
const feeRows = computed<FeeRow[]>(() => {
  const rows: FeeRow[] = [];
  let i = 0;
  const list = HOMEPAGE_FEE_ITEM_OPTIONS;
  while (i < list.length) {
    const start = list[i]!;
    let span = 1;
    while (i + span < list.length && list[i + span]!.category === start.category) {
      span += 1;
    }
    for (let j = 0; j < span; j += 1) {
      const item = list[i + j]!;
      rows.push({
        key: item.key as HomepageFeeItemKey,
        category: item.category,
        label: item.label,
        showCategory: j === 0,
        categoryRowspan: j === 0 ? span : 0,
      });
    }
    i += span;
  }
  return rows;
});

/**
 * 按大类切两列，尽量均分行数且不拆开同一费用类型（对齐费用清单弹窗）。
 */
const feeColumnPair = computed(() => {
  const rows = feeRows.value;
  if (rows.length === 0) {
    return { left: [] as FeeRow[], right: [] as FeeRow[] };
  }
  const groups: FeeRow[][] = [];
  let cursor = 0;
  while (cursor < rows.length) {
    const span = Math.max(1, rows[cursor]!.categoryRowspan);
    groups.push(rows.slice(cursor, cursor + span));
    cursor += span;
  }
  const total = rows.length;
  const target = Math.ceil(total / 2);
  let leftCount = 0;
  let splitAt = groups.length;
  for (let g = 0; g < groups.length; g += 1) {
    const next = leftCount + (groups[g]?.length ?? 0);
    if (next >= target) {
      splitAt = g + 1;
      break;
    }
    leftCount = next;
  }
  return {
    left: groups.slice(0, splitAt).flat(),
    right: groups.slice(splitAt).flat(),
  };
});

/**
 * 费用类型列合并单元格。
 */
function spanMethod(param: {
  row: FeeRow;
  column: { property?: string };
  rowIndex: number;
  columnIndex: number;
}): number[] | { rowspan: number; colspan: number } {
  if (param.columnIndex === 0 || param.column.property === 'category') {
    if (param.row.showCategory) {
      return { rowspan: param.row.categoryRowspan, colspan: 1 };
    }
    return { rowspan: 0, colspan: 0 };
  }
  return { rowspan: 1, colspan: 1 };
}
</script>

<template>
  <div class="hp-fee-form">
    <div class="hp-fee-form__summary">
      <ElFormItem label="总费用" class="hp-fee-form__sum-item" label-width="88px">
        <ElInputNumber
          v-model="form.medfee_sumamt"
          :min="0"
          :precision="2"
          :step="0.01"
          :controls="false"
          :disabled="readonly"
          class="w-full"
          @change="markDirty"
          :placeholder="HOMEPAGE_EMPTY_DISPLAY"
        />
      </ElFormItem>
      <ElFormItem label="自付金额" class="hp-fee-form__sum-item" label-width="88px">
        <ElInputNumber
          v-model="form.selfpay_amt"
          :min="0"
          :precision="2"
          :step="0.01"
          :controls="false"
          :disabled="readonly"
          class="w-full"
          @change="markDirty"
          :placeholder="HOMEPAGE_EMPTY_DISPLAY"
        />
      </ElFormItem>
    </div>

    <div class="hp-fee-form__columns">
      <ElTable
        :data="feeColumnPair.left"
        border
        class="hp-fee-form__table"
        :span-method="spanMethod"
      >
        <ElTableColumn prop="category" label="费用类型" width="120" align="center" show-overflow-tooltip />
        <ElTableColumn prop="label" label="费用项目" min-width="120" show-overflow-tooltip />
        <ElTableColumn label="金额（元）" width="128" align="right">
          <template #default="{ row }">
            <ElInputNumber
              :model-value="feeValue(row.key)"
              :min="0"
              :precision="2"
              :step="0.01"
              :controls="false"
              :disabled="readonly"
              class="w-full"
              @update:model-value="(v) => setFeeValue(row.key, v ?? undefined)"
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            />
          </template>
        </ElTableColumn>
      </ElTable>
      <ElTable
        :data="feeColumnPair.right"
        border
        class="hp-fee-form__table"
        :span-method="spanMethod"
      >
        <ElTableColumn prop="category" label="费用类型" width="120" align="center" show-overflow-tooltip />
        <ElTableColumn prop="label" label="费用项目" min-width="120" show-overflow-tooltip />
        <ElTableColumn label="金额（元）" width="128" align="right">
          <template #default="{ row }">
            <ElInputNumber
              :model-value="feeValue(row.key)"
              :min="0"
              :precision="2"
              :step="0.01"
              :controls="false"
              :disabled="readonly"
              class="w-full"
              @update:model-value="(v) => setFeeValue(row.key, v ?? undefined)"
              :placeholder="HOMEPAGE_EMPTY_DISPLAY"
            />
          </template>
        </ElTableColumn>
      </ElTable>
    </div>
  </div>
</template>

<style scoped>
.hp-fee-form {
  padding: 0;
  background: transparent;
  border: none;
  border-radius: 0;
}

.hp-fee-form__summary {
  display: grid;
  grid-template-columns: repeat(2, minmax(220px, 320px));
  gap: 8px 16px;
  margin-bottom: 8px;
}

.hp-fee-form__columns {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  align-items: start;
  min-width: 0;
}

.hp-fee-form__table {
  width: 100%;
  min-width: 0;
}

.hp-fee-form__table :deep(.el-table__header .cell),
.hp-fee-form__table :deep(.el-table__body .cell) {
  padding-left: 6px;
  padding-right: 6px;
}

.hp-fee-form__table :deep(.el-input-number) {
  width: 100%;
}

@media (max-width: 1100px) {
  .hp-fee-form__summary {
    grid-template-columns: 1fr;
  }

  .hp-fee-form__columns {
    grid-template-columns: 1fr;
  }
}
</style>
