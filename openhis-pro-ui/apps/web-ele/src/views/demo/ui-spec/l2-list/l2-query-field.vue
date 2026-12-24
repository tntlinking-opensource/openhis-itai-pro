<script lang="ts" setup>
defineOptions({ name: 'L2QueryField' });

interface Props {
  /** 字段标签 */
  label: string;
  /** 日期区间等占两格宽（§5.3） */
  wide?: boolean;
}

withDefaults(defineProps<Props>(), {
  wide: false,
});
</script>

<template>
  <div class="l2-query-field" :class="{ 'l2-query-field--wide': wide }">
    <label class="l2-query-field__label">{{ label }}</label>
    <div class="l2-query-field__control">
      <slot></slot>
    </div>
  </div>
</template>

<style scoped>
/**
 * 与 L3 ElFormItem(label-width=88) 同构：label 列含右侧 8px 内边，无额外 flex gap。
 * 这样「普通字段×2」外宽 = 「wide 日期」外宽，宽日期右缘才能对齐上一行第 2 列控件右缘（08 §5.3）。
 */
.l2-query-field {
  display: flex;
  flex-shrink: 0;
  align-items: center;
}

.l2-query-field__label {
  box-sizing: border-box;
  flex-shrink: 0;
  width: var(--l2-query-label-width);
  padding-right: 8px;
  color: var(--el-text-color-regular);
  font-size: 14px;
  line-height: 22px;
  text-align: right;
  white-space: nowrap;
}

.l2-query-field__control {
  width: var(--l2-query-control-width);
  flex-shrink: 0;
  min-width: 0;
}

.l2-query-field--wide .l2-query-field__control {
  /* 两格：ctrl + 行 gap8 + label + ctrl（右缘对齐上一行第 2 列控件） */
  width: calc(
    2 * var(--l2-query-control-width) + var(--l2-query-label-width) + 8px
  );
}

.l2-query-field__control :deep(.el-input),
.l2-query-field__control :deep(.el-select),
.l2-query-field__control :deep(.el-date-editor) {
  width: 100%;
  max-width: 100%;
  min-width: 0;
}
</style>
