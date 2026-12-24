<script setup lang="ts">
import { ElButton } from 'element-plus';

defineOptions({ name: 'MobileShellHeader' });

withDefaults(
  defineProps<{
    /** 副标题（科室 / 患者摘要） */
    meta?: string;
    showBack?: boolean;
    title: string;
    userText?: string;
  }>(),
  {
    meta: '',
    showBack: false,
    userText: '',
  },
);

const emit = defineEmits<{
  back: [];
  logout: [];
  refresh: [];
}>();
</script>

<template>
  <header class="m-mt-header">
    <div class="m-mt-header__row">
      <ElButton
        v-if="showBack"
        class="m-mt-header__btn"
        text
        type="primary"
        @click="emit('back')"
      >
        返回
      </ElButton>
      <div class="m-mt-header__meta">
        <h1 class="m-mt-header__title">{{ title }}</h1>
        <div v-if="userText || meta" class="m-mt-header__user">
          <template v-if="userText">{{ userText }}</template>
          <template v-if="userText && meta"> · </template>
          <template v-if="meta">{{ meta }}</template>
        </div>
      </div>
      <div class="m-mt-header__actions">
        <ElButton class="m-mt-header__btn" text type="primary" @click="emit('refresh')">
          刷新
        </ElButton>
        <ElButton class="m-mt-header__btn" text type="danger" @click="emit('logout')">
          退出
        </ElButton>
      </div>
    </div>
    <slot />
  </header>
</template>
