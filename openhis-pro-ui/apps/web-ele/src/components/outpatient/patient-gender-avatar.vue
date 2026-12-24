<!--
  门诊队列卡性别头像：与住院患者大屏男女插画统一。
-->
<script setup lang="ts">
import { computed } from 'vue';

defineOptions({ name: 'PatientGenderAvatar' });

const props = withDefaults(
  defineProps<{
    genderEnum?: null | number | string;
    genderEnumText?: null | string;
    /** 头像边长（px），队列小卡默认 28 */
    size?: number;
  }>(),
  {
    size: 28,
  },
);

type PatientGenderKind = 'female' | 'male' | 'unknown';

/** 解析性别：优先文案，其次枚举码 */
function resolveGenderKind(
  genderEnum: null | number | string | undefined,
  genderEnumText: null | string | undefined,
): PatientGenderKind {
  const text = String(genderEnumText ?? '').trim();
  if (/女|female|F/i.test(text)) return 'female';
  if (/男|male|M/i.test(text) && !/女/.test(text)) return 'male';
  const code = String(genderEnum ?? '')
    .trim()
    .toUpperCase();
  if (code === '2' || code === 'FEMALE' || code === 'F') return 'female';
  if (code === '1' || code === 'MALE' || code === 'M') return 'male';
  return 'unknown';
}

const genderKind = computed(() => resolveGenderKind(props.genderEnum, props.genderEnumText));

const isFemale = computed(() => genderKind.value === 'female');

const titleText = computed(() => {
  if (genderKind.value === 'female') return '女';
  if (genderKind.value === 'male') return '男';
  return '性别未知';
});

/** 边长：外层可设 --patient-gender-avatar-size 做分辨率适配，否则用 size */
const rootStyle = computed(() => ({
  width: `var(--patient-gender-avatar-size, ${props.size}px)`,
  height: `var(--patient-gender-avatar-size, ${props.size}px)`,
}));
</script>

<template>
  <span
    class="patient-gender-avatar"
    :class="{
      'patient-gender-avatar--female': isFemale,
      'patient-gender-avatar--male': !isFemale,
    }"
    :style="rootStyle"
    :title="titleText"
    role="img"
    :aria-label="titleText"
  >
    <!-- 女生：长发圆脸插画（住院患者大屏同源） -->
    <svg
      v-if="isFemale"
      viewBox="0 0 64 64"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
    >
      <circle cx="32" cy="32" r="32" fill="#fce7f3" />
      <path
        d="M14 34c1.2-12 7.8-20 18-20s16.8 8 18 20c0 0-2.2 2.4-5.4 3.2 0-7.6-5-13.4-12.6-13.4S19.4 29.6 19.4 37.2C16.2 36.4 14 34 14 34z"
        fill="#9d174d"
      />
      <ellipse cx="32" cy="30" rx="11.5" ry="12.5" fill="#f5d0b5" />
      <path
        d="M21.5 26.5c1.2-4.2 5-7 10.5-7s9.3 2.8 10.5 7c-1.8-2.6-5.2-4.2-10.5-4.2s-8.7 1.6-10.5 4.2z"
        fill="#9d174d"
      />
      <circle cx="27.2" cy="30.2" r="1.35" fill="#5b3a29" />
      <circle cx="36.8" cy="30.2" r="1.35" fill="#5b3a29" />
      <path
        d="M29.2 35.4c1.2 1.4 4.4 1.4 5.6 0"
        fill="none"
        stroke="#c06a6a"
        stroke-linecap="round"
        stroke-width="1.4"
      />
      <path
        d="M16 46.5c3.8-5.2 9.2-8 16-8s12.2 2.8 16 8C42.5 54 37.5 58 32 58s-10.5-4-16-11.5z"
        fill="#ec4899"
      />
    </svg>
    <!-- 男生：短发圆脸插画（住院患者大屏同源；未知性别也走男生默认） -->
    <svg v-else viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <circle cx="32" cy="32" r="32" fill="#dbeafe" />
      <path
        d="M20 24.5c1.5-7.5 6.8-12.5 12-12.5s10.5 5 12 12.5c-2.2-3.2-6.4-5.2-12-5.2s-9.8 2-12 5.2z"
        fill="#1e3a5f"
      />
      <ellipse cx="32" cy="30" rx="11.5" ry="12.5" fill="#f5d0b5" />
      <path
        d="M21.8 25.8c1.4-3.6 5-5.8 10.2-5.8s8.8 2.2 10.2 5.8c-1.6-2-4.8-3.2-10.2-3.2s-8.6 1.2-10.2 3.2z"
        fill="#1e3a5f"
      />
      <circle cx="27.2" cy="30.2" r="1.35" fill="#5b3a29" />
      <circle cx="36.8" cy="30.2" r="1.35" fill="#5b3a29" />
      <path
        d="M29.2 35.6c1.2 1.2 4.4 1.2 5.6 0"
        fill="none"
        stroke="#c06a6a"
        stroke-linecap="round"
        stroke-width="1.4"
      />
      <path
        d="M16 46.5c3.8-5.2 9.2-8 16-8s12.2 2.8 16 8C42.5 54 37.5 58 32 58s-10.5-4-16-11.5z"
        fill="#3b82f6"
      />
    </svg>
  </span>
</template>

<style scoped>
.patient-gender-avatar {
  display: inline-grid;
  flex-shrink: 0;
  place-items: center;
  overflow: hidden;
  border-radius: 50%;
  box-shadow: 0 1px 2px rgb(16 24 40 / 10%);
  background: transparent;
}

.patient-gender-avatar svg {
  display: block;
  width: 100%;
  height: 100%;
}
</style>
