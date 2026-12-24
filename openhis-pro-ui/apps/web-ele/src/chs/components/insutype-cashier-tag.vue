<script setup lang="ts">
import { computed } from 'vue';

import { ElTag } from 'element-plus';

import {
  formatInsutypeCashierLabel,
  insutypeCashierTagType,
} from '#/chs/constants/reconciliation';

/**
 * 挂号、收费窗口的险种标签（职工医保 / 居民医保 / 离休）。
 * 空码或非上述三码不渲染，费用性质文案由调用方另写。
 */
const props = defineProps<{
  /** 账户或读卡回填的险种码 */
  insutype?: null | string;
}>();

/** 仅 310/390/340 有文案，其余不占位 */
const label = computed(() => formatInsutypeCashierLabel(props.insutype));

/** 与住院登记队列同色：职工蓝、居民绿、离休灰 */
const tagType = computed(() => insutypeCashierTagType(props.insutype));
</script>

<template>
  <ElTag v-if="label" size="small" effect="plain" :type="tagType">{{ label }}</ElTag>
</template>
