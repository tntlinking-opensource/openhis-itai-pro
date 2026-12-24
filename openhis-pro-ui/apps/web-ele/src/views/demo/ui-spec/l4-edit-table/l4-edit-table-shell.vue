<script lang="ts" setup>
import './l4-edit-table.css';

defineOptions({ name: 'L4EditTableShell' });

interface Props {
  /** 是否展示底汇总条（非分页） */
  showSummary?: boolean;
}

withDefaults(defineProps<Props>(), {
  showSummary: false,
});
</script>

<template>
  <div class="l4-edit-table">
    <div v-if="$slots.toolbar" class="l4-edit-table__toolbar">
      <div class="l4-edit-table__toolbar-main">
        <slot name="toolbar"></slot>
      </div>
      <div v-if="$slots.toolbarExtra" class="l4-edit-table__toolbar-extra">
        <slot name="toolbarExtra"></slot>
      </div>
    </div>
    <div class="l4-edit-table__body">
      <slot></slot>
    </div>
    <div v-if="showSummary || $slots.summary" class="l4-edit-table__summary">
      <slot name="summary"></slot>
    </div>
  </div>
</template>
