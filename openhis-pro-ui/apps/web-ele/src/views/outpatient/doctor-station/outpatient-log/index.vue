<!--
  门诊医生站 · 日志 Tab（AS-OP-DOR-012）。
  院点字段显隐见 outpatient-log-fields.config；进 Tab/换患者 reload。
  初步诊断：只读展示本诊全部已开立诊断（后端换行拼接），诊断改在「诊断录入」。
-->
<script setup lang="ts">
import { computed, onActivated, onDeactivated, onMounted, ref, watch } from 'vue';

import {
  ElButton,
  ElDatePicker,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElInput,
  ElOption,
  ElRadio,
  ElRadioGroup,
  ElSelect,
  ElSkeleton,
} from 'element-plus';

import {
  FORM_KEYBOARD_GRID_NAV_KEYS,
  useFormKeyboardNavigation,
} from '#/hooks/use-form-keyboard-navigation';

import { useOutpatientLogTab } from './composables/use-outpatient-log-tab';

defineOptions({ name: 'DoctorStationOutpatientLogTab' });

const props = withDefaults(
  defineProps<{
    encounterId?: string;
    patientId?: string;
    /** 嵌在总览内：紧凑顶栏，靠 onMounted/watch 拉数（非独立 KeepAlive 页签） */
    embedded?: boolean;
  }>(),
  {
    encounterId: '',
    patientId: '',
    embedded: false,
  },
);

const {
  form,
  loading,
  saving,
  genderOptions,
  occupationOptions,
  contextReady,
  isFieldVisible,
  reload,
  save,
  applyOnsetDate,
  OUTPATIENT_LOG_FIRST_VISIT,
  OUTPATIENT_LOG_FOLLOW_UP,
} = useOutpatientLogTab(() => ({
  encounterId: props.encounterId,
  patientId: props.patientId,
}));

defineExpose({ reload, save, saving, contextReady });

/** KeepAlive 页签：仅激活时拉数；总览内嵌视为常亮 */
const isTabActive = ref(false);

/** 表单区：网格键盘导航（只读框不参与） */
const formAreaRef = ref<HTMLElement | null>(null);

const { handleFormKeydown } = useFormKeyboardNavigation(formAreaRef, {
  selectors:
    'input:not([disabled]):not([readonly]):not([type="hidden"]),' +
    'textarea:not([disabled]):not([readonly]),' +
    '.el-select .el-select__wrapper:not(.is-disabled)',
  keys: FORM_KEYBOARD_GRID_NAV_KEYS,
  navigationMode: 'grid',
  selectPolicy: true,
});

/** 激活并拉取当前就诊日志 */
function activateAndReload() {
  isTabActive.value = true;
  void reload();
}

onMounted(() => {
  if (props.embedded) {
    activateAndReload();
  }
});

onActivated(() => {
  activateAndReload();
});

onDeactivated(() => {
  if (!props.embedded) {
    isTabActive.value = false;
  }
});

watch(
  () => [props.encounterId, props.patientId] as const,
  () => {
    if (!isTabActive.value && !props.embedded) return;
    void reload();
  },
);

/** 性别下拉：ApiOption → ElSelect options */
const genderSelectOptions = computed(() =>
  genderOptions.value.map((o) => ({
    label: String(o.label ?? ''),
    value: String(o.value ?? ''),
  })),
);

/** 职业下拉：ApiOption → ElSelect options */
const occupationSelectOptions = computed(() =>
  occupationOptions.value.map((o) => ({
    label: String(o.label ?? ''),
    value: String(o.value ?? ''),
  })),
);

/** 发病日期：可选日期写入文本，仍可手改 */
const onsetDatePicker = computed({
  get(): null | string {
    const t = form.onsetText.trim();
    return /^\d{4}-\d{2}-\d{2}$/.test(t) ? t : null;
  },
  set(v: null | string) {
    applyOnsetDate(v);
  },
});
</script>

<template>
  <div
    class="outpatient-log-tab flex h-full min-h-0 flex-col overflow-hidden"
    :class="embedded ? 'outpatient-log-tab--embedded' : undefined"
  >
    <div
      class="border-border-base flex shrink-0 items-center gap-2 border-b px-4 py-2"
      :class="embedded ? 'justify-end' : 'justify-between'"
    >
      <div v-if="!embedded" class="text-foreground text-sm font-medium">门诊日志</div>
      <ElButton type="primary" :loading="saving" :disabled="!contextReady || loading" @click="save">
        保存
      </ElButton>
    </div>

    <div class="min-h-0 flex-1 overflow-auto px-4 py-4">
      <ElEmpty v-if="!contextReady" description="请先选择患者" />
      <ElSkeleton v-else-if="loading" :rows="8" animated />
      <div
        v-else
        ref="formAreaRef"
        class="outpatient-log-tab__form"
        :class="embedded ? 'w-full' : 'max-w-4xl'"
        @keydown.capture="handleFormKeydown"
      >
        <ElForm label-width="96px" @submit.prevent>
          <div class="outpatient-log-tab__grid">
          <!-- 就诊日期：业务日带出，不可改 -->
          <ElFormItem
            v-if="isFieldVisible('visitDate')"
            label="就诊日期"
            class="outpatient-log-tab__readonly"
          >
            <ElInput :model-value="form.visitDate" readonly class="w-full" />
          </ElFormItem>

          <ElFormItem v-if="isFieldVisible('firstEnum')" label="初诊/复诊">
            <ElRadioGroup v-model="form.firstEnum" class="outpatient-log-tab__visit-kind">
              <ElRadio :value="OUTPATIENT_LOG_FIRST_VISIT">初诊</ElRadio>
              <ElRadio :value="OUTPATIENT_LOG_FOLLOW_UP">复诊</ElRadio>
            </ElRadioGroup>
          </ElFormItem>

          <ElFormItem v-if="isFieldVisible('patientName')" label="姓名">
            <ElInput v-model="form.patientName" clearable maxlength="64" class="w-full" />
          </ElFormItem>

          <ElFormItem v-if="isFieldVisible('genderEnum')" label="性别">
            <ElSelect
              v-model="form.genderEnum"
              clearable
              filterable
              placeholder="请选择"
              class="w-full"
            >
              <ElOption
                v-for="item in genderSelectOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </ElFormItem>

          <!-- 年龄由生日派生，不可改 -->
          <ElFormItem
            v-if="isFieldVisible('ageText')"
            label="年龄"
            class="outpatient-log-tab__readonly"
          >
            <ElInput :model-value="form.ageText" readonly class="w-full" />
          </ElFormItem>

          <ElFormItem v-if="isFieldVisible('phone')" label="联系电话">
            <ElInput v-model="form.phone" clearable maxlength="32" class="w-full" />
          </ElFormItem>

          <ElFormItem v-if="isFieldVisible('idCard')" label="身份证号">
            <ElInput v-model="form.idCard" clearable maxlength="32" class="w-full" />
          </ElFormItem>

          <ElFormItem v-if="isFieldVisible('prfsEnum')" label="职业">
            <ElSelect
              v-model="form.prfsEnum"
              clearable
              filterable
              placeholder="请选择"
              class="w-full"
            >
              <ElOption
                v-for="item in occupationSelectOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </ElFormItem>

          <!-- 人群分类自险种带出，不可改 -->
          <ElFormItem
            v-if="isFieldVisible('populationCategoryText')"
            label="人群分类"
            class="outpatient-log-tab__readonly"
          >
            <ElInput :model-value="form.populationCategoryText" readonly class="w-full" />
          </ElFormItem>

          <!-- 医师：接诊医生带出，不可改 -->
          <ElFormItem
            v-if="isFieldVisible('doctorName')"
            label="医师"
            class="outpatient-log-tab__readonly"
          >
            <ElInput :model-value="form.doctorName" readonly class="w-full" />
          </ElFormItem>

          <ElFormItem
            v-if="isFieldVisible('address')"
            label="现住址"
            class="outpatient-log-tab__span-2"
          >
            <ElInput v-model="form.address" clearable maxlength="256" class="w-full" />
          </ElFormItem>

          <ElFormItem
            v-if="isFieldVisible('onsetText')"
            label="发病日期"
            class="outpatient-log-tab__span-2"
          >
            <div class="outpatient-log-tab__onset">
              <ElInput
                v-model="form.onsetText"
                clearable
                maxlength="64"
                placeholder="可选日期或手写，如 3天前"
                class="outpatient-log-tab__onset-input"
              />
              <ElDatePicker
                v-model="onsetDatePicker"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="选日期"
                class="outpatient-log-tab__onset-picker"
              />
            </div>
          </ElFormItem>

          <!-- 初步诊断：本诊全部诊断换行只读；改诊断请走诊断录入 -->
          <ElFormItem
            v-if="isFieldVisible('preliminaryDiagnosis')"
            label="初步诊断"
            class="outpatient-log-tab__span-2 outpatient-log-tab__readonly"
          >
            <ElInput
              :model-value="form.preliminaryDiagnosis"
              type="textarea"
              :rows="3"
              readonly
              placeholder="暂无诊断，请在「诊断录入」开立"
              class="outpatient-log-tab__diagnosis-textarea w-full"
            />
          </ElFormItem>

          <ElFormItem
            v-if="isFieldVisible('treatmentMethod')"
            label="治疗方法"
            class="outpatient-log-tab__span-2"
          >
            <ElInput
              v-model="form.treatmentMethod"
              type="textarea"
              :rows="2"
              maxlength="500"
              show-word-limit
              class="w-full"
            />
          </ElFormItem>

          <ElFormItem
            v-if="isFieldVisible('healthGuidance')"
            label="健康指导"
            class="outpatient-log-tab__span-2"
          >
            <ElInput
              v-model="form.healthGuidance"
              type="textarea"
              :rows="2"
              maxlength="500"
              show-word-limit
              class="w-full"
            />
          </ElFormItem>
          </div>
        </ElForm>
      </div>
    </div>
  </div>
</template>

<style scoped>
.outpatient-log-tab {
  /* 样式基线 09：编辑表单控件默认边 #b0b5bf */
  --ds-form-line: #b0b5bf;
  --ds-form-control-border: var(--ds-form-line);
}

.outpatient-log-tab--embedded {
  height: 100%;
  max-height: none;
  border: 1px solid var(--ds-form-line);
  border-radius: 8px;
  background: var(--el-bg-color);
}

.outpatient-log-tab__form {
  container-type: inline-size;
  container-name: outpatient-log-form;
}

.outpatient-log-tab__form :deep(.el-form-item) {
  width: 100%;
  max-width: 100%;
  margin-bottom: 0;
}

.outpatient-log-tab__form :deep(.el-form-item__content) {
  min-width: 0;
}

.outpatient-log-tab__form :deep(.el-input),
.outpatient-log-tab__form :deep(.el-select),
.outpatient-log-tab__form :deep(.el-textarea) {
  width: 100%;
}

.outpatient-log-tab__form :deep(.el-input__wrapper),
.outpatient-log-tab__form :deep(.el-select__wrapper),
.outpatient-log-tab__form :deep(.el-textarea__inner) {
  box-shadow: 0 0 0 1px var(--ds-form-control-border) inset !important;
}

.outpatient-log-tab__form :deep(.el-input__wrapper:hover),
.outpatient-log-tab__form :deep(.el-select__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset !important;
}

.outpatient-log-tab__form :deep(.el-input__wrapper.is-focus),
.outpatient-log-tab__form :deep(.el-select__wrapper.is-focused),
.outpatient-log-tab__form :deep(.el-textarea__inner:focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.outpatient-log-tab__readonly :deep(.el-input__wrapper),
.outpatient-log-tab__readonly :deep(.el-textarea__inner) {
  background-color: var(--el-fill-color-light);
}

.outpatient-log-tab__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  align-items: start;
}

.outpatient-log-tab__span-2 {
  grid-column: 1 / -1;
}

.outpatient-log-tab__visit-kind {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  min-height: 32px;
}

.outpatient-log-tab__onset {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.outpatient-log-tab__onset-input {
  flex: 1 1 auto;
  min-width: 0;
}

.outpatient-log-tab__onset-picker {
  flex: 0 0 148px;
  width: 148px !important;
}

.outpatient-log-tab__onset-picker :deep(.el-input) {
  width: 148px !important;
}

.outpatient-log-tab__diagnosis-textarea :deep(textarea) {
  line-height: 1.6;
  resize: vertical;
}

/* 抽屉/窄容器：按表单自身宽度减列，不另开视口断点 */
@container outpatient-log-form (max-width: 520px) {
  .outpatient-log-tab__grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
