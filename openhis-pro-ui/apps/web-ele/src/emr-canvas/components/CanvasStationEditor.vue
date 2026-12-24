<script setup lang="ts">
import type { IRange } from '@hufe921/canvas-editor';

import type { EmrStationDoc } from '#/utils/emr/types';

import { ElMessage, ElMessageBox } from 'element-plus';
import { markRaw, nextTick, onActivated, onBeforeUnmount, onMounted, ref, watch } from 'vue';

import CanvasEmrEditor from '#/emr-canvas/components/CanvasEmrEditor.vue';
import {
  editorDataOf,
  hasMeaningfulUnsavedChange,
  isBlankEmrDoc,
  sameJson,
} from '#/emr-canvas/draft/emr-dirty-check';
import {
  beginDraftOffer,
  cancelDraftOffer,
  endDraftOffer,
  isDraftOfferBusy,
  isDraftOfferSilenced,
  resumeDraftOffer,
  scheduleDraftOffer,
  silenceDraftOffer,
} from '#/emr-canvas/draft/emr-draft-offer-lock';
import { offerRestoreLocalDraft } from '#/emr-canvas/draft/offer-restore-local-draft';
import { asDraftId, useEmrLocalDraft } from '#/emr-canvas/draft/use-emr-local-draft';
import { stationDocToEditorData, wrapCanvasPayload } from '#/emr-canvas/station-bridge';

/** 外挂高度链：院点 override 生产包 scoped 会丢 */
import './canvas-station-editor.css';

defineOptions({ name: 'CanvasStationEditor' });

interface Props {
  modelValue?: EmrStationDoc | null;
  metadataValues?: Record<string, string>;
  readOnly?: boolean;
  /** 站内操作列位置：默认右侧；门诊可置左 */
  stationPosition?: 'start' | 'end';
  /** 本机草稿主键；空则不写 IndexedDB */
  docId?: string;
  /** 草稿上下文：打开时校验，防串患者 */
  draftPatientId?: string;
  draftEncounterId?: string;
  draftDocumentId?: string;
  draftDocumentTypeCode?: string;
  /** 本地草稿防抖毫秒，默认 800；刷新/退出走紧急同步落盘，不等待 */
  draftDebounceMs?: number;
  /**
   * 载入正文后是否自动询问恢复本机草稿。
   * 默认 false：由宿主按场景打开（当前仅住院医生站多开）。
   * 保存中途 create 落库等场景保持 false，避免打断。
   */
  autoOfferLocalDraft?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: null,
  metadataValues: () => ({}),
  readOnly: false,
  stationPosition: 'end',
  docId: '',
  draftPatientId: '',
  draftEncounterId: '',
  draftDocumentId: '',
  draftDocumentTypeCode: '',
  draftDebounceMs: 800,
  autoOfferLocalDraft: false,
});

const emit = defineEmits<{
  change: [];
  'update:modelValue': [EmrStationDoc];
}>();

const innerRef = ref<InstanceType<typeof CanvasEmrEditor> | null>(null);
const skipModelWatch = ref(false);
/** 打字只记脏，不把整篇文书拷进 v-model。页数多时每次 getValue 会明显卡。 */
const dirty = ref(false);
/** 仅医生改过纸面才为 true；打开/带入元数据不算 */
let userEdited = false;
let lastAppliedModelFp = '';
/**
 * 打开/保存成功时的纸面快照。getJSON 会回写 v-model，离开提示不能拿回写后的 modelValue 当基线。
 */
let savedBaseline: unknown = null;

function fingerprintModelValue(doc: unknown): string {
  try {
    return JSON.stringify(doc ?? null);
  } catch {
    return '';
  }
}

/** 当前纸面打成存盘信封。顺手回写 Tab，但打字路径不会走到这里。 */
function getJSON(): EmrStationDoc {
  const viewport = innerRef.value?.holdViewport?.() ?? innerRef.value?.captureScrollPosition?.();
  try {
    const data = innerRef.value?.getData?.() ?? stationDocToEditorData(props.modelValue);
    const payload = wrapCanvasPayload(data) as unknown as EmrStationDoc;
    skipModelWatch.value = true;
    lastAppliedModelFp = fingerprintModelValue(payload);
    emit('update:modelValue', markRaw(payload));
    void nextTick(() => {
      skipModelWatch.value = false;
    });
    return payload;
  } finally {
    innerRef.value?.releaseViewport?.(viewport);
  }
}

const localDraft = useEmrLocalDraft({
  debounceMs: props.draftDebounceMs,
  getDocId: () => asDraftId(props.docId),
  getContent: () => {
    try {
      return getJSON();
    } catch {
      return null;
    }
  },
  getMeta: () => ({
    patientId: props.draftPatientId,
    encounterId: props.draftEncounterId,
    documentId: props.draftDocumentId || undefined,
    documentTypeCode: props.draftDocumentTypeCode,
  }),
  isEnabled: () => !props.readOnly && Boolean(asDraftId(props.docId)),
});

/** 记下打开/保存后的纸面，供 isDirty / 草稿对比 */
function captureSavedBaseline(doc: unknown = props.modelValue) {
  savedBaseline = editorDataOf(doc) ?? doc ?? null;
}

/** 当前直播纸面（优先编辑器，否则信封里的 data） */
function liveEditorData(): unknown {
  const live = innerRef.value?.getData?.();
  if (live) return live;
  return editorDataOf(props.modelValue) ?? props.modelValue;
}

/** 离开提示：没改过、或纸面已回到保存快照 → 不算脏。不拿 v-model 当基线。 */
function isDirty(): boolean {
  if (props.readOnly) return false;
  if (!userEdited || !dirty.value) return false;
  try {
    const current = liveEditorData();
    const baseline = savedBaseline ?? editorDataOf(props.modelValue) ?? props.modelValue;
    if (!hasMeaningfulUnsavedChange(current, baseline)) return false;
  } catch {
    // 比不了时仍看用户改过标记
  }
  return true;
}

/** 保存成功 / 载入服务端后清内存脏；IndexedDB 需另调 clearDraft */
function markSaved() {
  userEdited = false;
  dirty.value = false;
  captureSavedBaseline(props.modelValue);
  localDraft.markSaved();
}

/** 恢复草稿后标脏（不立刻 getValue，交给防抖落盘） */
function markDirty() {
  if (props.readOnly) return;
  userEdited = true;
  dirty.value = true;
  resumeDraftOffer(asDraftId(props.docId));
  localDraft.markDirty();
}

/** 删除本机草稿并清脏 */
async function clearDraft() {
  userEdited = false;
  dirty.value = false;
  await localDraft.clearDraft();
}

/** 立即把当前纸面写入 IndexedDB（切 Tab / 关页前）；没改过不写 */
async function flushDraft() {
  if (!userEdited) return;
  if (!dirty.value && localDraft.status.value !== 'dirty') return;
  try {
    const current = liveEditorData();
    const baseline = savedBaseline ?? editorDataOf(props.modelValue) ?? props.modelValue;
    // 空纸、或改完又回到保存快照：不占草稿。不要拿已回写的 v-model 当「没改过」。
    if (isBlankEmrDoc(current) && isBlankEmrDoc(baseline)) {
      await localDraft.clearDraft();
      return;
    }
    if (!hasMeaningfulUnsavedChange(current, baseline)) {
      await localDraft.clearDraft();
      userEdited = false;
      dirty.value = false;
      localDraft.markSaved();
      return;
    }
  } catch {
    // 比不了则按脏稿落盘
  }
  await localDraft.flush();
}

function checkDraft() {
  return localDraft.checkDraft();
}

let skipOfferOnce = false;

/** 下一次正文变更跳过恢复弹窗（create 落库 keepEditorContent 等） */
function skipNextLocalDraftOffer() {
  skipOfferOnce = true;
}

function scheduleOfferLocalDraft() {
  const docId = asDraftId(props.docId);
  if (!docId) return;
  scheduleDraftOffer(docId, () => {
    void maybeOfferLocalDraft();
  });
}

/**
 * 产品层恢复：有本机草稿且与当前纸面不同 → 弹窗。
 * 打开未改过不写盘，因此多数时候 checkDraft 为空直接跳过。
 */
async function maybeOfferLocalDraft() {
  if (!props.autoOfferLocalDraft || props.readOnly) return;
  const docId = asDraftId(props.docId);
  if (!docId) return;
  if (skipOfferOnce) {
    skipOfferOnce = false;
    silenceDraftOffer(docId);
    return;
  }
  if (isDraftOfferSilenced(docId) || isDraftOfferBusy()) return;
  if (!beginDraftOffer()) return;
  try {
    await nextTick();
    const draft = await localDraft.checkDraft();
    if (!draft?.content || isBlankEmrDoc(draft.content)) {
      if (draft?.content && isBlankEmrDoc(draft.content)) {
        await localDraft.clearDraft();
      }
      return;
    }
    if (sameJson(draft.content, props.modelValue)) {
      // 切患者后纸面已是这份稿，不必问；草稿留下，刷新/崩溃还能救
      return;
    }
    const decision = await offerRestoreLocalDraft({
      draft,
      currentPatientId: props.draftPatientId,
      currentEncounterId: props.draftEncounterId,
      currentContent: props.modelValue,
    });
    silenceDraftOffer(docId);
    if (decision === 'skip') return;
    if (decision === 'discard') {
      await localDraft.clearDraft();
      userEdited = false;
      dirty.value = false;
      return;
    }
    const restored = draft.content as EmrStationDoc;
    const restoredFp = fingerprintModelValue(restored);
    if (!restored || restoredFp === fingerprintModelValue(props.modelValue)) {
      await localDraft.clearDraft();
      return;
    }
    skipModelWatch.value = true;
    lastAppliedModelFp = restoredFp;
    emit('update:modelValue', markRaw(restored));
    innerRef.value?.setData?.(stationDocToEditorData(restored));
    await nextTick();
    skipModelWatch.value = false;
    // 恢复的是未保存稿，允许落盘防闪退，但本会话不再弹窗
    userEdited = true;
    dirty.value = true;
    localDraft.markDirty();
    emit('change');
    ElMessage.success('已恢复本机未保存草稿');
  } catch {
    // 弹窗关闭/异常：不打断书写
  } finally {
    endDraftOffer();
  }
}

/** 带入患者/就诊元数据 */
function applyMetadata() {
  innerRef.value?.applyMetadata?.();
}

/**
 * 宿主按 conceptId 写入控件。
 * @param overwrite false=只填空槽（诊断自动带入）；true=覆盖已有值
 */
function applyHostMetadata(values: Record<string, string>, overwrite = true) {
  return innerRef.value?.applyHostMetadata?.(values, overwrite) ?? 0;
}

/** 诊断/医嘱空槽：只填尚无值的 conceptId */
function fillEmptyDiagnosisMetadata(values: Record<string, string>) {
  return applyHostMetadata(values, false);
}

function validateRequired() {
  return true;
}

function exitPageChromeEdit() {
  /* Canvas 页眉在编辑器内切换，无独立侧车退出 */
}

/** 内层画布实例，供病程标题插入 / 目录定位 */
function getEditor() {
  return innerRef.value?.getEditor?.() ?? null;
}

/** 交给内层 Canvas 编辑器打印 */
function printDocument() {
  return innerRef.value?.printDocument?.();
}

/** 快照 canvas 选区，供插入诊断/医嘱弹窗还原落点 */
function captureInsertRange() {
  return innerRef.value?.captureInsertRange?.() ?? null;
}

/** 在光标/冻结选区插入诊断、医嘱纯文本 */
function insertPlainText(text: string, range?: IRange | null) {
  const ok = innerRef.value?.insertPlainText?.(text, range) === true;
  if (ok) onInnerChange();
  return ok;
}

/** 画布内容变化：内层已挡过程序写纸，这里一律当用户改稿 */
function onInnerChange() {
  if (props.readOnly) return;
  userEdited = true;
  dirty.value = true;
  resumeDraftOffer(asDraftId(props.docId));
  localDraft.markDirty();
  emit('change');
}

watch(
  () => props.modelValue,
  (next) => {
    const fp = fingerprintModelValue(next);
    if (fp === lastAppliedModelFp) return;
    lastAppliedModelFp = fp;
    if (skipModelWatch.value) return;
    // 宿主换了文书（不是 getJSON 回写）：重新当干净基线
    userEdited = false;
    dirty.value = false;
    captureSavedBaseline(next);
    localDraft.markSaved();
    innerRef.value?.setData?.(stationDocToEditorData(next));
    scheduleOfferLocalDraft();
  },
);

watch(
  () => [asDraftId(props.docId), props.autoOfferLocalDraft, props.readOnly] as const,
  (curr, prev) => {
    if (curr[0] !== prev?.[0]) {
      cancelDraftOffer(prev?.[0] ?? '');
    }
    scheduleOfferLocalDraft();
  },
);

watch(
  () => props.readOnly,
  (ro) => {
    if (ro) {
      localDraft.markSaved();
    }
  },
);

onBeforeUnmount(() => {
  cancelDraftOffer(asDraftId(props.docId));
  if (isDraftOfferBusy()) {
    ElMessageBox.close();
    endDraftOffer();
  }
  if (!userEdited) return;
  // 子编辑器销毁前先紧急落盘（父 onBeforeUnmount 早于子）
  localDraft.flushUrgent();
});

onMounted(() => {
  captureSavedBaseline(props.modelValue);
  void nextTick(() => {
    markSaved();
    scheduleOfferLocalDraft();
  });
});

onActivated(() => {
  innerRef.value?.restoreScrollPosition?.();
});

defineExpose({
  getJSON,
  isDirty,
  markSaved,
  markDirty,
  clearDraft,
  flushDraft,
  flushUrgent: () => localDraft.flushUrgent(),
  draftStatus: () => localDraft.status.value,
  draftSavedAt: () => localDraft.lastSavedAt.value,
  checkDraft,
  skipNextLocalDraftOffer,
  maybeOfferLocalDraft,
  applyMetadata,
  applyHostMetadata,
  fillEmptyDiagnosisMetadata,
  validateRequired,
  exitPageChromeEdit,
  getEditor,
  captureInsertRange,
  insertPlainText,
  printDocument,
  captureScrollPosition: () => innerRef.value?.captureScrollPosition?.() ?? null,
  restoreScrollPosition: (pos?: unknown) => innerRef.value?.restoreScrollPosition?.(pos as never),
  holdViewport: () => innerRef.value?.holdViewport?.() ?? innerRef.value?.captureScrollPosition?.() ?? null,
  releaseViewport: (pos?: unknown) => innerRef.value?.releaseViewport?.(pos as never),
  resetViewport: () => innerRef.value?.resetViewport?.(),
});
</script>

<template>
  <CanvasEmrEditor
    ref="innerRef"
    class="canvas-station-editor"
    :model-value="stationDocToEditorData(modelValue)"
    :metadata-values="metadataValues"
    :read-only="readOnly"
    :station-position="stationPosition"
    :auto-apply-metadata="true"
    :auto-apply-overwrite="false"
    :show-metadata-sidebar="false"
    :enforce-metadata-runtime-locks="true"
    @change="onInnerChange"
  >
    <template v-if="$slots.print" #print>
      <slot name="print" />
    </template>
    <template v-if="$slots.host" #host>
      <slot name="host" />
    </template>
  </CanvasEmrEditor>
</template>
