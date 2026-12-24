import type { VxeGridPropTypes } from '#/adapter/vxe-table';

import { watch } from 'vue';

import { useCompactViewport } from '#/composables/use-compact-viewport';
import { withInvDocDetailColWidths } from '#/constants/layout/inventory-doc-compact-presets';

/**
 * 将库房明细列宽随视口同步到 gridOptions / vxe loadColumn。
 * 供尚未走 useInvDocDetailGrid、直接 useVbenVxeGrid 的主区复用。
 *
 * <p><b>硬门禁</b>：必须传 {@code getBaseColumns}，每次 apply 现取列（含货位 visible）。
 * 禁止再传初始化拍死的静态数组——保存/提审后 compact 回写会把已显货位列盖回 hidden。</p>
 */
export function bindInvDocCompactColumns(options: {
  /** 每次 apply 现取列定义（应调用 build*Columns()，反映当前货位显隐） */
  getBaseColumns: () => VxeGridPropTypes.Column[];
  gridOptions: { columns?: VxeGridPropTypes.Column[] };
  getGrid?: () => { loadColumn?: (cols: VxeGridPropTypes.Column[]) => void } | null | undefined;
}): void {
  const { isCompactViewport } = useCompactViewport();

  /** 按当前视口写回列宽（基列每次现取） */
  function applyColumns(): void {
    const next = withInvDocDetailColWidths(options.getBaseColumns(), isCompactViewport.value);
    options.gridOptions.columns = next;
    options.getGrid?.()?.loadColumn?.(next);
  }

  watch(
    isCompactViewport,
    () => {
      applyColumns();
    },
    { immediate: true },
  );
}
