<script setup lang="ts">
import type { Command } from '@hufe921/canvas-editor';

import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';

import { Close, Rank, Search } from '@element-plus/icons-vue';
import {
  ElButton,
  ElCheckbox,
  ElIcon,
  ElInput,
  ElMessage,
  ElMessageBox,
} from 'element-plus';

defineOptions({ name: 'FindReplaceDialog' });

export type FindReplaceTab = 'find' | 'replace';

const props = withDefaults(
  defineProps<{
    modelValue: boolean;
    /** 打开时落在查找或替换页 */
    tab?: FindReplaceTab;
    command: Command | null;
    /**
     * 每次 Ctrl+H/F 或工具栏打开递增；面板已打开时也能重新带入选区并抢回焦点
     */
    openSession?: number;
  }>(),
  {
    modelValue: false,
    tab: 'replace',
    command: null,
    openSession: 0,
  },
);

const emit = defineEmits<{
  'update:modelValue': [boolean];
  'update:tab': [FindReplaceTab];
}>();

const findKeyword = ref('');
const replaceText = ref('');
const findRegex = ref(false);
const findIgnoreCase = ref(true);
const findNav = ref('-/0');
const matchCount = ref(0);
const findInputRef = ref<{ focus?: () => void; input?: HTMLInputElement } | null>(null);
/** 与上次 executeSearch 条件一致时，下一处/上一处只导航不重搜 */
const lastSearchSignature = ref('');
/** 抵消 canvas-editor render 里 setTimeout(focus agent) 抢焦点 */
let focusRetryTimer: ReturnType<typeof setTimeout> | null = null;

const panelRef = ref<HTMLElement | null>(null);
const pos = ref({ left: 0, top: 72 });
const dragging = ref(false);
let dragOffsetX = 0;
let dragOffsetY = 0;

/** 选区过长/跨段时不塞进查找框，避免整段病历误入 */
const MAX_SEED_LENGTH = 200;

const visible = computed({
  get: () => props.modelValue,
  set: (open) => emit('update:modelValue', open),
});

const activeTab = computed({
  get: () => props.tab,
  set: (tab) => emit('update:tab', tab),
});

function placePanel() {
  const width = 420;
  pos.value = {
    left: Math.max(24, window.innerWidth - width - 48),
    top: 72,
  };
}

function releaseEditorFocus() {
  // hideCursor 只藏光标；blur 会清选区——打开前已读完 getRangeText，可安全 blur
  props.command?.executeBlur?.();
}

function focusNativeInput(
  elInput: { focus?: () => void; input?: HTMLInputElement } | null,
  select = false,
) {
  if (!elInput) return;
  elInput.focus?.();
  const native = elInput.input;
  if (!native) return;
  native.focus({ preventScroll: true });
  if (select) native.select();
}

function clearFocusRetry() {
  if (focusRetryTimer != null) {
    clearTimeout(focusRetryTimer);
    focusRetryTimer = null;
  }
}

/** 把焦点钉在查找框；延时再抢一次，压过 canvas-editor search/render 的 agent focus */
function focusFindInput(select = true) {
  clearFocusRetry();
  const pin = () => {
    props.command?.executeHideCursor?.();
    focusNativeInput(findInputRef.value, select);
  };
  void nextTick(() => {
    pin();
    // canvas-editor drawCursor 默认 setTimeout(0) 抢 agent，这里再钉一次
    focusRetryTimer = setTimeout(pin, 0);
  });
}

function seedFindFromSelection() {
  const raw = props.command?.getRangeText?.() ?? '';
  const selected = raw.replaceAll('\u200b', '').trim();
  if (!selected) return;
  if (selected.length > MAX_SEED_LENGTH) return;
  if (/[\r\n]/.test(selected)) return;
  findKeyword.value = selected;
}

function onPanelPointerDown() {
  // 用户点浮层时取消「钉回查找框」的延时抢焦，并松开编辑器 agent
  clearFocusRetry();
  props.command?.executeHideCursor?.();
}

function onPanelFocusIn() {
  // Tab 到「替换为」等控件时，同样取消延时抢焦
  clearFocusRetry();
}

function onOpenPanel() {
  placePanel();
  seedFindFromSelection();
  releaseEditorFocus();
  focusFindInput(true);
}

watch(
  () => [props.modelValue, props.openSession] as const,
  ([open], [wasOpen]) => {
    if (open) {
      // 首次打开或同开状态下再次 Ctrl+H/F：都重新带选区并抢焦点
      onOpenPanel();
      return;
    }
    if (!wasOpen) return;
    clearFocusRetry();
    props.command?.executeSearch(null);
    lastSearchSignature.value = '';
    findNav.value = '-/0';
    matchCount.value = 0;
  },
);

function searchSignature() {
  return `${findKeyword.value}\0${findRegex.value ? 1 : 0}\0${findIgnoreCase.value ? 1 : 0}`;
}

function refreshFindNav() {
  const info = props.command?.getSearchNavigateInfo();
  if (!info) {
    findNav.value = '-/0';
    matchCount.value = 0;
    return;
  }
  matchCount.value = info.count;
  // getSearchNavigateInfo：已定位时 index 从 1 起；未定位为 0
  findNav.value =
    info.count > 0 ? `${info.index > 0 ? info.index : '-'}/${info.count}` : '-/0';
}

/**
 * 执行高亮查找。
 * @param restoreFocus 为 true 时搜完钉回查找框（按钮/回车）；失焦触发时传 false，以免抢「替换为」
 */
function applyFind(restoreFocus = true) {
  const keyword = findKeyword.value ? findKeyword.value : null;
  props.command?.executeSearch(keyword, {
    isRegEnable: findRegex.value,
    isIgnoreCase: findIgnoreCase.value,
  });
  lastSearchSignature.value = keyword ? searchSignature() : '';
  refreshFindNav();
  if (restoreFocus) {
    // search() 默认 render 会抢 agent 焦点，搜完钉回查找框
    focusFindInput(false);
    return;
  }
  // 失焦查找：只挡 editor agent，不抢回查找框
  clearFocusRetry();
  void nextTick(() => {
    props.command?.executeHideCursor?.();
    focusRetryTimer = setTimeout(() => {
      props.command?.executeHideCursor?.();
    }, 0);
  });
}

/** 查找框失焦即搜（Word 习惯）；空内容则清高亮 */
function onFindBlur() {
  if (!findKeyword.value) {
    if (!lastSearchSignature.value) return;
    props.command?.executeSearch(null);
    lastSearchSignature.value = '';
    findNav.value = '-/0';
    matchCount.value = 0;
    return;
  }
  if (lastSearchSignature.value === searchSignature()) return;
  applyFind(false);
}

/** 条件变了才重搜；返回是否已有匹配 */
function ensureSearch(): boolean {
  if (!findKeyword.value) {
    ElMessage.warning('请输入查找内容');
    focusFindInput(false);
    return false;
  }
  if (lastSearchSignature.value !== searchSignature()) {
    applyFind(true);
  } else {
    refreshFindNav();
  }
  if (matchCount.value <= 0) {
    ElMessage.info('未找到匹配项');
    focusFindInput(false);
    return false;
  }
  return true;
}

function findNext() {
  if (!ensureSearch()) return;
  props.command?.executeSearchNavigateNext();
  refreshFindNav();
  focusFindInput(false);
}

function findPrev() {
  if (!ensureSearch()) return;
  props.command?.executeSearchNavigatePre();
  refreshFindNav();
  focusFindInput(false);
}

function replaceCurrent() {
  if (!ensureSearch()) return;
  const info = props.command?.getSearchNavigateInfo();
  if (!info || info.count <= 0) {
    ElMessage.info('未找到匹配项');
    focusFindInput(false);
    return;
  }
  // option.index 为 0 基；navigateInfo.index 已定位时从 1 起，未定位为 0（按首条换）
  const index = Math.max(0, (info.index > 0 ? info.index : 1) - 1);
  props.command?.executeReplace(replaceText.value, { index });
  applyFind();
}

async function replaceAll() {
  if (!ensureSearch()) return;
  try {
    await ElMessageBox.confirm(
      `是否将全部 ${matchCount.value} 处「${findKeyword.value}」替换为「${replaceText.value}」？`,
      '全部替换',
      { type: 'warning', confirmButtonText: '全部替换', cancelButtonText: '取消' },
    );
  } catch {
    focusFindInput(false);
    return;
  }
  props.command?.executeReplace(replaceText.value);
  applyFind();
  ElMessage.success('已完成全部替换');
}

function onFindEnter() {
  findNext();
}

function onReplaceEnter() {
  replaceCurrent();
}

function closePanel() {
  visible.value = false;
}

/** 仅在浮层内拦截；正文可继续选中/复制，浮层不关 */
function onPanelKeydown(evt: KeyboardEvent) {
  if (evt.key === 'Escape') {
    evt.preventDefault();
    closePanel();
    return;
  }
  if (!(evt.ctrlKey || evt.metaKey) || evt.altKey || evt.shiftKey) return;
  const key = evt.key.toLowerCase();
  if (key === 'h') {
    evt.preventDefault();
    activeTab.value = 'replace';
    seedFindFromSelection();
    releaseEditorFocus();
    focusFindInput(true);
    return;
  }
  if (key === 'f') {
    evt.preventDefault();
    activeTab.value = 'find';
    seedFindFromSelection();
    releaseEditorFocus();
    focusFindInput(true);
  }
}

function onDragStart(evt: MouseEvent) {
  if (evt.button !== 0) return;
  const target = evt.target as HTMLElement | null;
  if (target?.closest('button, input, textarea, a, .el-checkbox')) return;
  const panel = panelRef.value;
  if (!panel) return;
  dragging.value = true;
  dragOffsetX = evt.clientX - pos.value.left;
  dragOffsetY = evt.clientY - pos.value.top;
  window.addEventListener('mousemove', onDragMove);
  window.addEventListener('mouseup', onDragEnd);
  evt.preventDefault();
}

function onDragMove(evt: MouseEvent) {
  if (!dragging.value) return;
  const panel = panelRef.value;
  const width = panel?.offsetWidth ?? 440;
  const height = panel?.offsetHeight ?? 280;
  const maxLeft = Math.max(8, window.innerWidth - width - 8);
  const maxTop = Math.max(8, window.innerHeight - height - 8);
  pos.value = {
    left: Math.min(maxLeft, Math.max(8, evt.clientX - dragOffsetX)),
    top: Math.min(maxTop, Math.max(8, evt.clientY - dragOffsetY)),
  };
}

function onDragEnd() {
  dragging.value = false;
  window.removeEventListener('mousemove', onDragMove);
  window.removeEventListener('mouseup', onDragEnd);
}

onBeforeUnmount(() => {
  clearFocusRetry();
  onDragEnd();
});
</script>

<template>
  <Teleport to="body">
    <div
      v-show="visible"
      ref="panelRef"
      class="find-replace-float"
      :class="{ 'is-dragging': dragging }"
      :style="{ left: `${pos.left}px`, top: `${pos.top}px` }"
      role="dialog"
      aria-label="查找和替换"
      @mousedown.capture="onPanelPointerDown"
      @focusin.capture="onPanelFocusIn"
      @keydown.capture="onPanelKeydown"
    >
      <header class="find-replace-float__header" @mousedown="onDragStart">
        <div class="find-replace-float__title">
          <span class="find-replace-float__badge">
            <el-icon :size="14"><Search /></el-icon>
          </span>
          <div class="find-replace-float__title-text">
            <strong>查找和替换</strong>
            <span>可拖动 · 不挡住正文编辑</span>
          </div>
        </div>
        <div class="find-replace-float__header-actions">
          <span class="find-replace-float__drag-hint" title="拖动移动">
            <el-icon :size="14"><Rank /></el-icon>
          </span>
          <button type="button" class="find-replace-float__icon-btn" title="关闭" @click="closePanel">
            <el-icon :size="14"><Close /></el-icon>
          </button>
        </div>
      </header>

      <div class="find-replace-float__tabs" role="tablist">
        <button
          type="button"
          role="tab"
          class="find-replace-float__tab"
          :class="{ 'is-active': activeTab === 'find' }"
          :aria-selected="activeTab === 'find'"
          @click="activeTab = 'find'"
        >
          查找
        </button>
        <button
          type="button"
          role="tab"
          class="find-replace-float__tab"
          :class="{ 'is-active': activeTab === 'replace' }"
          :aria-selected="activeTab === 'replace'"
          @click="activeTab = 'replace'"
        >
          替换
        </button>
      </div>

      <div class="find-replace-float__body">
        <div class="find-replace-float__field">
          <span>查找内容</span>
          <el-input
            ref="findInputRef"
            v-model="findKeyword"
            clearable
            placeholder="输入要查找的内容"
            @blur="onFindBlur"
            @keyup.enter="onFindEnter"
          />
        </div>

        <div v-if="activeTab === 'replace'" class="find-replace-float__field">
          <span>替换为</span>
          <el-input
            v-model="replaceText"
            clearable
            placeholder="输入替换后的内容"
            @keyup.enter="onReplaceEnter"
          />
        </div>

        <div class="find-replace-float__options">
          <el-checkbox v-model="findIgnoreCase">忽略大小写</el-checkbox>
          <el-checkbox v-model="findRegex">正则表达式</el-checkbox>
        </div>
      </div>

      <footer class="find-replace-float__footer">
        <div class="find-replace-float__status">
          <span class="find-replace-float__status-dot" :class="{ 'is-hit': matchCount > 0 }" />
          找到 <em>{{ matchCount }}</em> 个匹配项
          <span v-if="matchCount > 0" class="find-replace-float__nav">当前 {{ findNav }}</span>
        </div>
        <div class="find-replace-float__actions">
          <el-button @click="findPrev">上一处</el-button>
          <el-button @click="findNext">下一处</el-button>
          <template v-if="activeTab === 'replace'">
            <el-button @click="replaceCurrent">替换</el-button>
            <el-button @click="replaceAll">全部替换</el-button>
          </template>
        </div>
      </footer>
    </div>
  </Teleport>
</template>

<style scoped>
.find-replace-float {
  position: fixed;
  z-index: 3100;
  display: flex;
  flex-direction: column;
  width: 420px;
  overflow: hidden;
  color: #222;
  background: #fff;
  border: 1px solid #bbb;
  border-radius: 8px;
  box-shadow:
    0 12px 28px rgb(0 0 0 / 14%),
    0 2px 6px rgb(0 0 0 / 6%);
  font-family: 'Microsoft YaHei', 'PingFang SC', 'Segoe UI', sans-serif;
  font-size: 13px;
  line-height: 1.4;
}

.find-replace-float__header,
.find-replace-float__tabs,
.find-replace-float__footer {
  user-select: none;
}

.find-replace-float__body :deep(input) {
  user-select: text;
}

.find-replace-float.is-dragging {
  opacity: 0.96;
  cursor: grabbing;
}

.find-replace-float__header {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  cursor: grab;
  background: #fff;
  border-bottom: 1px solid #ddd;
}

.find-replace-float__title {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
}

.find-replace-float__badge {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  color: #333;
  background: #fff;
  border: 1px solid #ccc;
  border-radius: 6px;
}

.find-replace-float__title-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.find-replace-float__title-text strong {
  font-size: 14px;
  font-weight: 700;
  line-height: 1.2;
  color: #111;
}

.find-replace-float__title-text span {
  font-size: 12px;
  color: #666;
}

.find-replace-float__header-actions {
  display: flex;
  gap: 4px;
  align-items: center;
}

.find-replace-float__drag-hint {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  color: #777;
}

.find-replace-float__icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  color: #333;
  cursor: pointer;
  background: #fff;
  border: 1px solid #bbb;
  border-radius: 6px;
}

.find-replace-float__icon-btn:hover {
  background: #eee;
  border-color: #999;
}

.find-replace-float__tabs {
  display: flex;
  gap: 4px;
  padding: 8px 12px 0;
  background: #fff;
}

.find-replace-float__tab {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 72px;
  padding: 7px 14px;
  color: #555;
  cursor: pointer;
  background: transparent;
  border: 1px solid transparent;
  border-bottom: 0;
  border-radius: 6px 6px 0 0;
  font-size: 13px;
  font-weight: 600;
}

.find-replace-float__tab.is-active {
  color: #111;
  background: #fff;
  border-color: #ddd;
  box-shadow: inset 0 -2px 0 #222;
}

.find-replace-float__body {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
  background: #fff;
  border-top: 1px solid #ddd;
}

.find-replace-float__field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.find-replace-float__field > span {
  font-size: 12px;
  font-weight: 600;
  color: #333;
}

.find-replace-float__field :deep(.el-input__wrapper) {
  border-radius: 6px;
  box-shadow: 0 0 0 1px #aaa inset;
}

.find-replace-float__field :deep(.el-input__inner) {
  font-size: 13px;
  color: #111;
}

.find-replace-float__field :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px #333 inset;
}

.find-replace-float__options {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  padding-top: 2px;
}

.find-replace-float__options :deep(.el-checkbox__label) {
  font-size: 13px;
  color: #333;
}

.find-replace-float__options :deep(.el-checkbox__inner) {
  border-color: #888;
}

.find-replace-float__options :deep(.el-checkbox__input.is-checked .el-checkbox__inner) {
  background-color: #222;
  border-color: #222;
}

.find-replace-float__options :deep(.el-checkbox__input.is-checked + .el-checkbox__label) {
  color: #111;
}

.find-replace-float__footer {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 10px 12px 12px;
  background: #fff;
  border-top: 1px solid #ddd;
}

.find-replace-float__status {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  font-size: 12px;
  color: #444;
}

.find-replace-float__status em {
  margin: 0 2px;
  color: #111;
  font-style: normal;
  font-weight: 700;
}

.find-replace-float__status-dot {
  width: 7px;
  height: 7px;
  background: #bbb;
  border-radius: 50%;
}

.find-replace-float__status-dot.is-hit {
  background: #222;
}

.find-replace-float__nav {
  margin-left: 4px;
  color: #555;
}

.find-replace-float__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}

.find-replace-float__actions :deep(.el-button) {
  margin: 0;
  min-width: 72px;
  height: 30px;
  color: #222;
  background: #fff;
  border-color: #888;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 600;
}

.find-replace-float__actions :deep(.el-button:hover),
.find-replace-float__actions :deep(.el-button:focus) {
  color: #111;
  background: #f5f5f5;
  border-color: #555;
}
</style>
