<script setup lang="ts">
import { useReportTableHeight } from '../use-report-table-height';

defineOptions({ name: 'ReportTableScroll' });

interface Props {
  initialHeight?: number;
}

const props = withDefaults(defineProps<Props>(), {
  initialHeight: 420,
});

const {
  tableWrapRef,
  tableHeight,
  updateTableHeight,
  scheduleUpdateTableHeight,
  bindTableResizeObserver,
} = useReportTableHeight(props.initialHeight);

defineExpose({
  tableWrapRef,
  tableHeight,
  /** 列表页 getList 后请调此方法：内部会等布局稳定再量高，避免首屏盖住分页。 */
  updateTableHeight: scheduleUpdateTableHeight,
  scheduleUpdateTableHeight,
  /** 仅同步量一次（ResizeObserver 已用）；一般业务勿直接调。 */
  updateTableHeightSync: updateTableHeight,
  bindTableResizeObserver,
});
</script>

<template>
  <div ref="tableWrapRef" class="report-list-page__table-scroll">
    <slot :table-height="tableHeight" />
  </div>
</template>
