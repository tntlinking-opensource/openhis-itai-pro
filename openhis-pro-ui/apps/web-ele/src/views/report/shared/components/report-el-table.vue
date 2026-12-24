<script setup lang="ts">
import type { CSSProperties } from 'vue';

import { ElTable } from 'element-plus';

import { REPORT_TABLE_CLASS } from '../report-list-page-classes';

defineOptions({ name: 'ReportElTable', inheritAttrs: false });

interface Props {
  loading?: boolean;
  stripe?: boolean;
}

withDefaults(defineProps<Props>(), {
  stripe: true,
});

/**
 * 表头对齐：优先列 headerAlign / align；未声明时默认 center。
 * 费用、数量列应与单元格同向 right（见 style-baseline/05-对齐、08-数据列表）。
 */
function resolveHeaderCellStyle({
  column,
}: {
  column: { headerAlign?: string; align?: string };
}): CSSProperties {
  const align = column.headerAlign || column.align || 'center';
  return { textAlign: align as CSSProperties['textAlign'] };
}
</script>

<template>
  <ElTable
    v-bind="$attrs"
    v-loading="loading"
    :stripe="stripe"
    :border="false"
    empty-text="暂无数据"
    :header-cell-style="resolveHeaderCellStyle"
    :class="REPORT_TABLE_CLASS"
  >
    <slot />
  </ElTable>
</template>

<style scoped lang="scss">
.report-list-page__table {
  /*
   * L3 纸表：
   * - 主题浅头（跟肤）
   * - 无竖线；浅横线（须同时锁 --el-table-border，EP 用该复合变量画底边）
   * - 行高略紧凑扫读；禁止深色悬停/选中
   */
  --el-table-header-bg-color: var(--el-color-primary-light-9);
  --l3-row-line: #d0d3da;
  --el-table-border-color: var(--l3-row-line);
  --el-table-border: 1px solid var(--l3-row-line);
  --l3-stripe-bg: color-mix(in srgb, var(--el-color-primary) 4%, #fff);
  --l3-row-pad-y: 6px;

  width: 100%;
  font-size: 13px;
  background: #fff;

  :deep(.el-table__inner-wrapper) {
    &::before,
    &::after {
      display: none;
    }
  }

  :deep(.el-table__border-left-patch) {
    display: none;
  }

  :deep(th.el-table__cell) {
    height: auto;
    padding: var(--l3-row-pad-y) 0;
    font-size: 13px;
    font-weight: 600;
    color: var(--el-text-color-primary);
    background: var(--el-color-primary-light-9);
    border-top: none;
    border-right: none !important;
    border-bottom: 1px solid var(--el-color-primary-light-5);
  }

  /* 与 EP 固定列表头同级，避免打包后回落白底 */
  :deep(.el-table__header-wrapper tr th.el-table-fixed-column--left),
  :deep(.el-table__header-wrapper tr th.el-table-fixed-column--right) {
    background-color: var(--el-color-primary-light-9);
  }

  :deep(td.el-table__cell) {
    height: auto;
    padding: var(--l3-row-pad-y) 0;
    color: var(--el-text-color-regular);
    background-color: #fff;
    border-right: none !important;
    /* EP 默认 border-bottom: var(--el-table-border)；再强制一遍防被主题盖掉 */
    border-bottom: var(--el-table-border) !important;
  }

  :deep(.el-table__body tr.el-table__row--striped > td.el-table__cell) {
    background: var(--l3-stripe-bg);
  }

  :deep(.el-table__body tr.el-table__row--striped > td.el-table-fixed-column--left),
  :deep(.el-table__body tr.el-table__row--striped > td.el-table-fixed-column--right) {
    background: var(--l3-stripe-bg);
  }

  /* 关闭行悬停变色：保持斑马 / 业务行底 */
  :deep(.el-table__body tr:hover > td.el-table__cell),
  :deep(.el-table__body tr:hover > td.el-table-fixed-column--left),
  :deep(.el-table__body tr:hover > td.el-table-fixed-column--right) {
    background-color: #fff !important;
  }

  :deep(.el-table__body tr.el-table__row--striped:hover > td.el-table__cell),
  :deep(.el-table__body tr.el-table__row--striped:hover > td.el-table-fixed-column--left),
  :deep(.el-table__body tr.el-table__row--striped:hover > td.el-table-fixed-column--right) {
    background-color: var(--l3-stripe-bg) !important;
  }

  :deep(.cell) {
    padding-right: 8px;
    padding-left: 8px;
    line-height: 1.4;
  }

  /* L3 无竖线：列组也不画左边线 */
  :deep(th.report-list-page__col-group-start),
  :deep(td.report-list-page__col-group-start) {
    border-left: none !important;
  }

  :deep(.report-list-page__num-cell .cell) {
    font-variant-numeric: tabular-nums;
  }

  :deep(.report-list-page__amount-cell .cell) {
    font-weight: 500;
    color: var(--el-text-color-primary);
  }

  :deep(.el-table-fixed-column--left.is-last-column::before) {
    box-shadow: inset 8px 0 8px -8px rgb(15 23 42 / 10%);
  }

  /*
   * 退费/退药/冲减：整行 danger，覆盖单元格默认色与金额列强调色。
   * ElTag 自带色不强制覆盖。
   */
  :deep(.el-table__body tr.report-list-page__refund-row > td.el-table__cell),
  :deep(.el-table__body tr.report-list-page__refund-row > td.el-table-fixed-column--left),
  :deep(.el-table__body tr.report-list-page__refund-row > td.el-table-fixed-column--right),
  :deep(.el-table__body tr.report-list-page__refund-row > td.el-table__cell .cell),
  :deep(.el-table__body tr.report-list-page__refund-row .report-list-page__amount-cell .cell),
  :deep(.el-table__body tr.report-list-page__refund-row .report-list-page__busno) {
    color: var(--el-color-danger);
  }

  :deep(.el-table__body tr.report-list-page__refund-row:hover > td.el-table__cell),
  :deep(.el-table__body tr.report-list-page__refund-row:hover > td.el-table-fixed-column--left),
  :deep(.el-table__body tr.report-list-page__refund-row:hover > td.el-table-fixed-column--right) {
    color: var(--el-color-danger);
  }

  /*
   * 账批≠实发批：warning 底色提示（不改正额）；可与退行 danger 字色并存。
   */
  :deep(.el-table__body tr.report-list-page__lot-mismatch-row > td.el-table__cell),
  :deep(.el-table__body tr.report-list-page__lot-mismatch-row > td.el-table-fixed-column--left),
  :deep(.el-table__body tr.report-list-page__lot-mismatch-row > td.el-table-fixed-column--right) {
    background-color: var(--el-color-warning-light-9);
  }

  :deep(.el-table__body tr.report-list-page__lot-mismatch-row:hover > td.el-table__cell),
  :deep(
    .el-table__body tr.report-list-page__lot-mismatch-row:hover > td.el-table-fixed-column--left
  ),
  :deep(
    .el-table__body tr.report-list-page__lot-mismatch-row:hover > td.el-table-fixed-column--right
  ) {
    background-color: var(--el-color-warning-light-8);
  }
}
</style>

<style lang="scss">
@use '../report-list-page-table-cells.scss';

/*
 * 外挂双保险：院点打包可能丢 scoped。
 * L3 纸表：表头不再画短竖隔，避免「格子纸」感。
 */
.report-list-page__table {
  --l3-row-line: #d0d3da;
  --el-table-border-color: var(--l3-row-line);
  --el-table-border: 1px solid var(--l3-row-line);

  th.el-table__cell:not(.gutter):not(:last-child)::after {
    display: none;
  }

  /* 无竖线 + 浅横线：覆盖 EP / 主题，含固定列 */
  .el-table__body td.el-table__cell,
  .el-table__body td.el-table-fixed-column--left,
  .el-table__body td.el-table-fixed-column--right,
  .el-table__footer td.el-table__cell {
    border-right: none !important;
    border-bottom: 1px solid var(--l3-row-line) !important;
  }

  .el-table__body tr.report-list-page__lot-mismatch-row > td.el-table__cell,
  .el-table__body tr.report-list-page__lot-mismatch-row > td.el-table-fixed-column--left,
  .el-table__body tr.report-list-page__lot-mismatch-row > td.el-table-fixed-column--right {
    background-color: var(--el-color-warning-light-9);
  }

  .el-table__body tr.report-list-page__lot-mismatch-row:hover > td.el-table__cell,
  .el-table__body tr.report-list-page__lot-mismatch-row:hover > td.el-table-fixed-column--left,
  .el-table__body tr.report-list-page__lot-mismatch-row:hover > td.el-table-fixed-column--right {
    background-color: var(--el-color-warning-light-8);
  }
}
</style>
