<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';

import { ElMessage } from 'element-plus';

import { compareHm } from '../services/temperature-sheet-time-format';

defineOptions({
  name: 'TemperatureSheetBottomTimePicker',
});

interface Props {
  /** 可选最早时分 HH:mm；早于该值的选项禁用 */
  minHm?: string;
}

const props = withDefaults(defineProps<Props>(), {
  minHm: '',
});

const modelValue = defineModel<string>({ default: '' });

const visible = ref(false);
const inputText = ref('');
const inputRef = ref<null | { focus: () => void }>(null);
const fieldRef = ref<HTMLElement | null>(null);
const draftHour = ref(0);
const draftMinute = ref(0);
const hourListRef = ref<HTMLElement | null>(null);
const minuteListRef = ref<HTMLElement | null>(null);
/** 避免 model 回写打断正在输入 */
const isEditing = ref(false);
/** 输完主动关面板时，忽略「输入框仍聚焦则保持打开」 */
const forceClosing = ref(false);

const hourOptions = Array.from({ length: 24 }, (_, hour) => hour);
const minuteOptions = Array.from({ length: 60 }, (_, minute) => minute);

const minParsed = computed(() => {
  const text = props.minHm?.trim();
  if (!text) {
    return null;
  }
  return parseHmParts(text);
});

const draftTimeText = computed(
  () => `${String(draftHour.value).padStart(2, '0')}:${String(draftMinute.value).padStart(2, '0')}`,
);

watch(
  modelValue,
  (value) => {
    if (isEditing.value) {
      return;
    }
    inputText.value = (value ?? '').trim();
  },
  { immediate: true },
);

/** 解析完整 HH:mm */
function parseHmParts(value: string): { hour: number; minute: number } | null {
  const match = /^(\d{1,2}):(\d{2})$/.exec((value ?? '').trim());
  if (!match) {
    return null;
  }
  const hour = Number(match[1]);
  const minute = Number(match[2]);
  if (!Number.isFinite(hour) || hour < 0 || hour > 23) {
    return null;
  }
  if (!Number.isFinite(minute) || minute < 0 || minute > 59) {
    return null;
  }
  return { hour, minute };
}

/**
 * 输入掩码：只收数字；写完两位小时立刻带出冒号。
 * 例：1 → 14 → 14: → 14:0 → 14:05
 */
function maskTimeInput(raw: string): string {
  const digits = (raw ?? '').replace(/\D/g, '').slice(0, 4);
  if (!digits) {
    return '';
  }

  let hourDigits = digits.slice(0, 2);
  let minuteDigits = digits.slice(2);

  if (hourDigits.length >= 1 && Number(hourDigits[0]) > 2) {
    hourDigits = '2';
  }
  if (hourDigits.length === 2) {
    const hour = Number(hourDigits);
    if (hour > 23) {
      hourDigits = '23';
    }
  }

  if (minuteDigits.length >= 1 && Number(minuteDigits[0]) > 5) {
    minuteDigits = `5${minuteDigits.slice(1)}`.slice(0, 2);
  }
  if (minuteDigits.length === 2) {
    const minute = Number(minuteDigits);
    if (minute > 59) {
      minuteDigits = '59';
    }
  }

  // 两位小时写完立刻出冒号
  if (hourDigits.length < 2) {
    return hourDigits;
  }
  return `${hourDigits}:${minuteDigits}`;
}

/** 规范化为 HH:mm */
function normalizeTypedHm(raw: string): null | string {
  const masked = maskTimeInput(raw);
  const parsed = parseHmParts(masked);
  if (parsed) {
    return `${String(parsed.hour).padStart(2, '0')}:${String(parsed.minute).padStart(2, '0')}`;
  }
  // 仅小时或「14:」：补 :00
  const hourOnly = /^(\d{1,2}):?$/.exec(masked);
  if (hourOnly) {
    const hour = Number(hourOnly[1]);
    if (hour >= 0 && hour <= 23) {
      return `${String(hour).padStart(2, '0')}:00`;
    }
  }
  return null;
}

/** 当前 model 或现在的时分 */
function resolveFallbackHm(): { hour: number; minute: number } {
  const fromModel = parseHmParts(modelValue.value);
  if (fromModel) {
    return fromModel;
  }
  const fromInput = parseHmParts(maskTimeInput(inputText.value));
  if (fromInput) {
    return fromInput;
  }
  const now = new Date();
  return { hour: now.getHours(), minute: now.getMinutes() };
}

function isHourDisabled(hour: number): boolean {
  const min = minParsed.value;
  if (!min) {
    return false;
  }
  return hour < min.hour;
}

function isMinuteDisabled(minute: number): boolean {
  const min = minParsed.value;
  if (!min) {
    return false;
  }
  if (draftHour.value !== min.hour) {
    return false;
  }
  return minute < min.minute;
}

function clampDraftToMin(): void {
  const min = minParsed.value;
  if (!min) {
    return;
  }
  if (draftHour.value < min.hour) {
    draftHour.value = min.hour;
    draftMinute.value = min.minute;
    return;
  }
  if (draftHour.value === min.hour && draftMinute.value < min.minute) {
    draftMinute.value = min.minute;
  }
}

function syncDraftFromModel(): void {
  const parsed = resolveFallbackHm();
  draftHour.value = parsed.hour;
  draftMinute.value = parsed.minute;
  clampDraftToMin();
}

function syncDraftFromInputText(): void {
  const masked = maskTimeInput(inputText.value);
  const digits = masked.replace(/\D/g, '');
  if (digits.length >= 1 && digits.length < 2) {
    const hourHint = Number(digits[0]) * 10;
    if (hourHint >= 0 && hourHint <= 23) {
      draftHour.value = hourHint;
    }
  }
  if (digits.length >= 2) {
    const hour = Number(digits.slice(0, 2));
    if (hour >= 0 && hour <= 23) {
      draftHour.value = hour;
    }
  }
  if (digits.length === 3) {
    // 只敲了分钟十位时，先跳到 00/10/…/50
    const minuteHint = Number(digits[2]) * 10;
    if (minuteHint >= 0 && minuteHint <= 50) {
      draftMinute.value = minuteHint;
    }
  }
  if (digits.length === 4) {
    const minute = Number(digits.slice(2));
    if (minute >= 0 && minute <= 59) {
      draftMinute.value = minute;
    }
  }
  clampDraftToMin();
}

function handleSelectHour(hour: number): void {
  if (isHourDisabled(hour)) {
    return;
  }
  draftHour.value = hour;
  clampDraftToMin();
  inputText.value = draftTimeText.value;
}

function handleSelectMinute(minute: number): void {
  if (isMinuteDisabled(minute)) {
    return;
  }
  draftMinute.value = minute;
  inputText.value = draftTimeText.value;
}

/** 列表滚到指定时/分（用 scrollTop，比 scrollIntoView 更稳） */
async function scrollOptionIntoView(listEl: HTMLElement | null, value: number): Promise<void> {
  await nextTick();
  if (!listEl) {
    return;
  }
  const target = listEl.querySelector<HTMLElement>(`[data-value="${value}"]`);
  if (!target) {
    return;
  }
  const top = target.offsetTop - listEl.clientHeight / 2 + target.offsetHeight / 2;
  listEl.scrollTop = Math.max(0, top);
}

/** 下拉时分滚到当前草稿位置 */
async function scrollDraftIntoView(): Promise<void> {
  await scrollOptionIntoView(hourListRef.value, draftHour.value);
  await scrollOptionIntoView(minuteListRef.value, draftMinute.value);
}

/** 提交成功后关掉下拉并失焦 */
function closeAfterCommit(): void {
  forceClosing.value = true;
  isEditing.value = false;
  visible.value = false;
  resolveNativeInput()?.blur();
}

function commitHm(hm: string): boolean {
  const minHm = props.minHm?.trim();
  if (minHm && compareHm(hm, minHm) < 0) {
    ElMessage.warning(`测量时间不能早于入院时间 ${minHm}`);
    inputText.value = (modelValue.value ?? '').trim();
    return false;
  }
  modelValue.value = hm;
  inputText.value = hm;
  return true;
}

function resolveNativeInput(): HTMLInputElement | null {
  return fieldRef.value?.querySelector('input') ?? null;
}

async function openPanel(): Promise<void> {
  syncDraftFromModel();
  visible.value = true;
  await scrollDraftIntoView();
}

/** 点输入框本身不关；输完/点外面/确定/取消才关 */
async function handleVisibleChange(open: boolean): Promise<void> {
  if (!open) {
    if (forceClosing.value) {
      visible.value = false;
      forceClosing.value = false;
      return;
    }
    const active = document.activeElement;
    if (active && fieldRef.value?.contains(active)) {
      visible.value = true;
      return;
    }
    visible.value = false;
    return;
  }
  await openPanel();
}

function focusInputAndSelect(): void {
  inputRef.value?.focus?.();
  resolveNativeInput()?.select?.();
}

async function handleFieldMouseDown(event: MouseEvent): Promise<void> {
  event.preventDefault();
  isEditing.value = true;
  focusInputAndSelect();
  if (!visible.value) {
    await openPanel();
  }
}

/** 仅标记编辑中；不在 focus 时自动打开（抽屉打开程序聚焦会误弹出到左下角） */
function handleInputFocus(): void {
  isEditing.value = true;
}

/** 输入时：两位小时立刻出冒号；下拉跟跳；输满 4 位提交并关面板 */
function handleInput(value: string): void {
  const masked = maskTimeInput(value);
  inputText.value = masked;
  syncDraftFromInputText();
  void scrollDraftIntoView();
  if (masked.replace(/\D/g, '').length === 4) {
    const normalized = normalizeTypedHm(masked);
    if (normalized && commitHm(normalized)) {
      closeAfterCommit();
    }
  }
}

function handleInputCommit(): boolean {
  const normalized = normalizeTypedHm(inputText.value);
  if (!normalized) {
    if (inputText.value.trim()) {
      ElMessage.warning('请输入正确时间，如 14:00');
    }
    inputText.value = (modelValue.value ?? '').trim();
    return false;
  }
  return commitHm(normalized);
}

function handleInputBlur(): void {
  window.setTimeout(() => {
    const active = document.activeElement;
    if (active?.closest?.('.temperature-sheet-time-field-popper')) {
      return;
    }
    if (active && fieldRef.value?.contains(active)) {
      return;
    }
    isEditing.value = false;
    handleInputCommit();
  }, 0);
}

function handleInputKeydown(event: Event | KeyboardEvent): void {
  const keyEvent = event as KeyboardEvent;
  if (keyEvent.key === 'Escape') {
    forceClosing.value = true;
    visible.value = false;
    isEditing.value = false;
    inputText.value = (modelValue.value ?? '').trim();
    resolveNativeInput()?.blur();
    return;
  }
  if (keyEvent.key !== 'Enter') {
    return;
  }
  keyEvent.preventDefault();
  if (handleInputCommit()) {
    closeAfterCommit();
  }
}

function handleConfirm(): void {
  if (!commitHm(draftTimeText.value)) {
    clampDraftToMin();
    return;
  }
  closeAfterCommit();
}

function handleCancel(): void {
  forceClosing.value = true;
  visible.value = false;
  isEditing.value = false;
  inputText.value = (modelValue.value ?? '').trim();
}

watch(visible, async (open) => {
  if (!open) {
    return;
  }
  await scrollDraftIntoView();
});

onBeforeUnmount(() => {
  visible.value = false;
});
</script>

<template>
  <ElPopover
    :hide-after="0"
    :persistent="true"
    :popper-options="{
      strategy: 'fixed',
      modifiers: [{ name: 'eventListeners', options: { scroll: false, resize: true } }],
    }"
    :visible="visible"
    :width="220"
    placement="bottom-start"
    popper-class="temperature-sheet-fill-popper temperature-sheet-time-field-popper"
    trigger="click"
    @update:visible="handleVisibleChange"
  >
    <template #reference>
      <div ref="fieldRef" class="bottom-time-trigger" @mousedown="handleFieldMouseDown">
        <ElInput
          ref="inputRef"
          :model-value="inputText"
          placeholder="HH:mm"
          @blur="handleInputBlur"
          @focus="handleInputFocus"
          @input="handleInput"
          @keydown="handleInputKeydown"
        />
      </div>
    </template>

    <div class="time-field-panel" @mousedown.prevent>
      <div class="time-field-columns">
        <div ref="hourListRef" class="time-field-column">
          <button
            v-for="hour in hourOptions"
            :key="`h-${hour}`"
            class="time-field-option"
            :class="{ 'is-active': hour === draftHour, 'is-disabled': isHourDisabled(hour) }"
            :data-value="hour"
            :disabled="isHourDisabled(hour)"
            type="button"
            @click="handleSelectHour(hour)"
          >
            {{ String(hour).padStart(2, '0') }}
          </button>
        </div>
        <div ref="minuteListRef" class="time-field-column">
          <button
            v-for="minute in minuteOptions"
            :key="`m-${minute}`"
            class="time-field-option"
            :class="{
              'is-active': minute === draftMinute,
              'is-disabled': isMinuteDisabled(minute),
            }"
            :data-value="minute"
            :disabled="isMinuteDisabled(minute)"
            type="button"
            @click="handleSelectMinute(minute)"
          >
            {{ String(minute).padStart(2, '0') }}
          </button>
        </div>
      </div>
      <div class="time-field-footer">
        <button class="time-field-action" type="button" @click="handleCancel">取消</button>
        <button class="time-field-action is-primary" type="button" @click="handleConfirm">
          确定
        </button>
      </div>
    </div>
  </ElPopover>
</template>

<style scoped>
.bottom-time-trigger {
  width: 100%;
  box-sizing: border-box;
}
.bottom-time-trigger :deep(.el-input) {
  width: 100%;
}
.time-field-panel {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.time-field-columns {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
}
.time-field-column {
  height: 180px;
  overflow: auto;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-fill-color-blank);
}
.time-field-option {
  display: block;
  width: 100%;
  margin: 0;
  padding: 8px 0;
  border: none;
  background: transparent;
  font-size: 14px;
  color: var(--el-text-color-regular);
  text-align: center;
  cursor: pointer;
}
.time-field-option.is-active {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  font-weight: 700;
}
.time-field-option.is-disabled {
  color: var(--el-text-color-disabled);
  cursor: not-allowed;
  opacity: 0.45;
}
.time-field-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
.time-field-action {
  margin: 0;
  padding: 2px 8px;
  border: none;
  background: transparent;
  font-size: 13px;
  color: var(--el-text-color-regular);
  cursor: pointer;
}
.time-field-action.is-primary {
  color: var(--el-color-primary);
  font-weight: 600;
}
</style>
