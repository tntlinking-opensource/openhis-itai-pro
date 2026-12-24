<script setup lang="ts">
import type { EmrStationDoc } from '#/utils/emr/types';

import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue';

import {
  ElAlert,
  ElButton,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElMessage,
  ElMessageBox,
  ElTag,
} from 'element-plus';

import SectionTitle from '#/components/layouts/section-title.vue';
import StationTriPaneLayout from '#/components/layouts/station-tri-pane-layout.vue';
import CanvasStationEditor from '#/emr-canvas/components/CanvasStationEditor.vue';
import { DEMO_PATIENT_METADATA } from '#/emr-canvas/constants/emr-metadata';
import { flushAllEmrDraftsUrgent } from '#/emr-canvas/draft/emr-draft-flush-bus';
import { resetDraftOfferLockForTests } from '#/emr-canvas/draft/emr-draft-offer-lock';
import {
  deleteEmrCanvasDraft,
  deleteEmrCanvasDraftBackup,
  getEmrCanvasDraft,
  getEmrCanvasDraftBackup,
  listEmrCanvasDrafts,
} from '#/emr-canvas/draft/emr-draft-store';
import { fill, t } from '#/emr-canvas/templates/canvas-kit';
import { wrapCanvasPayload } from '#/emr-canvas/utils/emr-content';

/** 外挂布局：压测页避免 scoped 在院点包丢失 */
import './emr-draft-dirty-lab.css';

/**
 * 主类型 T1：左槽队列 / 中编辑器 / 右日志。假患者文书槽，字段契约对不上 PatientCard，故自绘队列。
 */
defineOptions({ name: 'EmrDraftDirtyLabPage' });

const CRASH_REASON_KEY = 'emr-ddl-crash-reason';
const ACTIVE_SLOT_KEY = 'emr-ddl-active-slot';
const LEGACY_LAB_DOC_ID = 'emr-draft-lab-violent-test';

interface LabPatient {
  id: string;
  name: string;
  encounterId: string;
}

interface LabDocType {
  code: string;
  title: string;
}

interface LabSlot {
  patientId: string;
  patientName: string;
  encounterId: string;
  docCode: string;
  title: string;
  docId: string;
  recordDoc: EmrStationDoc;
  /** 本页打开后是否进过这槽：刷新后第一次进要问草稿 */
  openedThisSession: boolean;
}

interface RosterRow {
  docId: string;
  label: string;
  patientId: string;
  idb: boolean;
  ls: boolean;
  updatedAt: null | number;
  /** 稿上的 patientId 和槽位对不上 */
  mismatch: boolean;
}

interface SlotGroupDoc {
  slot: LabSlot;
  roster: RosterRow | undefined;
}

interface SlotGroup {
  patient: LabPatient;
  docs: SlotGroupDoc[];
}

const LAB_PATIENTS: LabPatient[] = [
  { id: 'lab-p-zhang', name: '张三', encounterId: 'lab-e-zhang' },
  { id: 'lab-p-li', name: '李四', encounterId: 'lab-e-li' },
  { id: 'lab-p-wang', name: '王五', encounterId: 'lab-e-wang' },
];

const LAB_DOCS: LabDocType[] = [
  { code: 'admission', title: '入院记录' },
  { code: 'progress', title: '病程记录' },
];

/** 压测稿主键：患者 + 文书类型，互不覆盖 */
function labDocId(patientId: string, docCode: string): string {
  return `emr-draft-lab-${patientId}-${docCode}`;
}

/** 带患者/文书名的纸面，方便肉眼看有没有串台 */
function buildLabPaper(patientName: string, docTitle: string): EmrStationDoc {
  return wrapCanvasPayload({
    header: [],
    main: [
      t(`患者：${patientName}　文书：${docTitle}\n`),
      t('姓名：'),
      fill('患者姓名', 'patientName', 80),
      t('  性别：'),
      fill('性别', 'gender', 40),
      t('\n'),
      t('未改字不落盘。改字后刷新/退出/保存失败应留下本机稿，且不得串到别人。'),
    ],
    footer: [],
  }) as unknown as EmrStationDoc;
}

/** 六个槽：三人 × 两份文书 */
function buildSlots(): LabSlot[] {
  const rows: LabSlot[] = [];
  for (const patient of LAB_PATIENTS) {
    for (const doc of LAB_DOCS) {
      rows.push({
        patientId: patient.id,
        patientName: patient.name,
        encounterId: patient.encounterId,
        docCode: doc.code,
        title: doc.title,
        docId: labDocId(patient.id, doc.code),
        recordDoc: buildLabPaper(patient.name, doc.title),
        openedThisSession: false,
      });
    }
  }
  return rows;
}

/** 刷新后回到上次患者/文书 */
function readSavedSlot(): { docCode: string; patientId: string } | null {
  try {
    const raw = sessionStorage.getItem(ACTIVE_SLOT_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as { docCode?: string; patientId?: string };
    const patientOk = LAB_PATIENTS.some((p) => p.id === parsed.patientId);
    const docOk = LAB_DOCS.some((d) => d.code === parsed.docCode);
    if (!patientOk || !docOk || !parsed.patientId || !parsed.docCode) return null;
    return { patientId: parsed.patientId, docCode: parsed.docCode };
  } catch {
    return null;
  }
}

const savedSlot = readSavedSlot();
const crashReasonOnLoad = sessionStorage.getItem(CRASH_REASON_KEY);
const slots = ref<LabSlot[]>(buildSlots());
const activePatientId = ref(savedSlot?.patientId ?? LAB_PATIENTS[0].id);
const activeDocCode = ref(savedSlot?.docCode ?? LAB_DOCS[0].code);
const mounted = ref(true);
const mountKey = ref(1);
/** 整页刷新后当前槽要问草稿；会话内已打开过的槽不再问 */
const offerOnMount = ref(true);
const editorRef = ref<InstanceType<typeof CanvasStationEditor> | null>(null);
const busy = ref(false);
const saveHang = ref(false);
const logs = ref<string[]>([]);
const roster = ref<RosterRow[]>([]);
const draftCount = ref(0);
const labDraftCount = ref(0);
const dirtyFlag = ref(false);
const draftStatus = ref('saved');
const draftSavedAt = ref<null | number>(null);

/** 当前患者 + 文书槽 */
const currentSlot = computed(() => {
  const hit = slots.value.find(
    (row) =>
      row.patientId === activePatientId.value && row.docCode === activeDocCode.value,
  );
  return hit ?? slots.value[0];
});

/** 左栏按患者分组的六槽队列，带上对照表状态 */
const slotGroups = computed((): SlotGroup[] => {
  const groups: SlotGroup[] = [];
  for (const patient of LAB_PATIENTS) {
    const docs: SlotGroupDoc[] = [];
    for (const slot of slots.value) {
      if (slot.patientId !== patient.id) continue;
      docs.push({
        slot,
        roster: roster.value.find((row) => row.docId === slot.docId),
      });
    }
    groups.push({ patient, docs });
  }
  return groups;
});

/** 当前槽在对照表里的一行 */
const currentRosterRow = computed(() =>
  roster.value.find((row) => row.docId === currentSlot.value.docId),
);

/** 记一行日志 */
function log(line: string) {
  const time = new Date().toLocaleTimeString('zh-CN', { hour12: false });
  logs.value = [`${time} ${line}`, ...logs.value].slice(0, 120);
}

/** 毫秒时间戳打成时分秒 */
function formatTs(ms: null | number): string {
  if (!ms) return '无';
  return new Date(ms).toLocaleTimeString('zh-CN', { hour12: false });
}

/** 等一拍，给 contentChange / 落盘留时间 */
function wait(ms: number): Promise<void> {
  return new Promise((resolve) => {
    window.setTimeout(() => resolve(), ms);
  });
}

/** 是否压测稿（含旧单 key） */
function isLabDocId(docId: string): boolean {
  return docId.startsWith('emr-draft-lab-') || docId === LEGACY_LAB_DOC_ID;
}

/** 记下当前患者文书，刷新后仍停在这槽 */
function persistActiveSlot() {
  sessionStorage.setItem(
    ACTIVE_SLOT_KEY,
    JSON.stringify({
      patientId: activePatientId.value,
      docCode: activeDocCode.value,
    }),
  );
}

/** 把编辑器纸面刷回当前槽，切走后再回来还在 */
function captureActivePaper() {
  const slot = currentSlot.value;
  try {
    const live = editorRef.value?.getJSON?.();
    if (live) slot.recordDoc = live;
  } catch {
    // 编辑器已卸
  }
}

/** 切患者/文书：有未保存才问，点离开只换槽不清稿 */
async function confirmLeaveIfDirty(): Promise<boolean> {
  const dirty = editorRef.value?.isDirty?.() === true;
  if (!dirty) return true;
  try {
    await ElMessageBox.confirm('当前有未保存的病历，是否离开？', '提示', {
      type: 'warning',
      confirmButtonText: '离开',
      cancelButtonText: '继续编辑',
    });
    log('切槽：有脏稿，点了离开（纸面和草稿都保留）');
    return true;
  } catch {
    log('切槽：继续编辑，未换患者/文书');
    return false;
  }
}

/** 刷脏标记和全部压测槽的 IDB/LS 对照表 */
async function refreshStatus() {
  const slot = currentSlot.value;
  dirtyFlag.value = editorRef.value?.isDirty?.() === true;
  draftStatus.value = editorRef.value?.draftStatus?.() ?? 'saved';
  draftSavedAt.value = editorRef.value?.draftSavedAt?.() ?? null;

  let all: Awaited<ReturnType<typeof listEmrCanvasDrafts>> = [];
  try {
    all = await listEmrCanvasDrafts();
  } catch {
    all = [];
  }
  draftCount.value = all.length;
  labDraftCount.value = all.filter((row) => isLabDocId(row.docId)).length;

  const rows: RosterRow[] = [];
  for (const item of slots.value) {
    let idb = false;
    let idbAt: null | number = null;
    let idbPatient = '';
    try {
      const rec = await getEmrCanvasDraft(item.docId);
      idb = rec?.content != null;
      idbAt = rec?.updatedAt ?? null;
      idbPatient = String(rec?.patientId ?? '');
    } catch {
      idb = false;
    }
    const ls = getEmrCanvasDraftBackup(item.docId);
    const lsAt = ls?.updatedAt ?? null;
    const lsPatient = String(ls?.patientId ?? '');
    const newerPatient = (lsAt ?? 0) > (idbAt ?? 0) ? lsPatient : idbPatient;
    const updatedAt = Math.max(idbAt ?? 0, lsAt ?? 0) || null;
    rows.push({
      docId: item.docId,
      label: `${item.patientName}·${item.title}`,
      patientId: item.patientId,
      idb,
      ls: ls?.content != null,
      updatedAt,
      mismatch: Boolean(newerPatient && newerPatient !== item.patientId),
    });
  }
  roster.value = rows;

  const cur = rows.find((row) => row.docId === slot.docId);
  if (cur?.mismatch) {
    log(`串台：${cur.label} 稿上的患者 id 对不上`);
  }
}

const statusText = computed(() => {
  const slot = currentSlot.value;
  const dirty = dirtyFlag.value ? '脏' : '干净';
  const mem = formatTs(draftSavedAt.value);
  const cur = roster.value.find((row) => row.docId === slot.docId);
  const idb = cur?.idb ? 'IDB' : '无IDB';
  const ls = cur?.ls ? 'LS' : '无LS';
  return (
    `${slot.patientName}/${slot.title} · ${dirty} · ${draftStatus.value}` +
    ` · 内存 ${mem} · ${idb} · ${ls}` +
    ` · 压测 ${labDraftCount.value} · 库内 ${draftCount.value}`
  );
});

/** 当前槽是否有本机稿（对照表） */
const currentHasDraft = computed(() => {
  const cur = roster.value.find((row) => row.docId === currentSlot.value.docId);
  return Boolean(cur?.idb || cur?.ls);
});

/** 槽位草稿短文案：无稿 / IDB / LS / 串台 */
function slotDraftLabel(row: RosterRow | undefined): string {
  if (row?.mismatch) return '串台';
  if (!row || (!row.idb && !row.ls)) return '无稿';
  const bits: string[] = [];
  if (row.idb) bits.push('IDB');
  if (row.ls) bits.push('LS');
  return bits.join(' · ');
}

/** 槽位草稿 Tag 类型：认存储态，不认文案 */
function slotDraftTagType(
  row: RosterRow | undefined,
): 'danger' | 'info' | 'success' {
  if (row?.mismatch) return 'danger';
  if (row?.idb || row?.ls) return 'success';
  return 'info';
}

/** 是否当前正在编辑的槽 */
function isActiveSlot(patientId: string, docCode: string): boolean {
  return patientId === activePatientId.value && docCode === activeDocCode.value;
}

/** 点对照表格子：切到该患者文书 */
async function onPickRosterCell(patientId: string, docCode: string) {
  if (busy.value) return;
  if (!(await switchSlot(patientId, docCode))) return;
  const slot = currentSlot.value;
  log(`切到 ${slot.patientName}/${slot.title}`);
}

/** 「更多」里的次要压测动作 */
function onMoreCommand(command: string) {
  if (busy.value) return;
  switch (command) {
    case 'cross':
      void checkCrossPatient();
      return;
    case 'writeTwo':
      void writeTwoDocsForCurrentPatient();
      return;
    case 'writeAllReload':
      void writeAllThenReload();
      return;
    case 'clearAll':
      void clearAllLabDrafts();
      return;
    case 'reloadDebounce':
      void typeThenReloadAfterDebounce();
      return;
    case 'hangSave':
      void hangSaveThenReload();
      return;
    case 'timeout':
      void simulateSaveTimeout();
      return;
    case 'logout':
      void simulateLogoutReload();
      return;
    case 'hide':
      void simulateHideTab();
      return;
    case 'saveOk':
      void simulateSaveSuccess();
      return;
    case 'remount10':
      void remountMany(10);
      return;
    case 'remount1':
      void remountOnce();
      return;
    case 'meta':
      void applyDemoMeta();
      return;
    case 'type':
      void typeSample();
      return;
    case 'leave':
      void tryLeave();
      return;
    case 'flush':
      void flushNow();
      return;
    case 'urgent':
      flushUrgentNow();
      return;
    case 'resetPaper':
      void resetPaper();
      return;
    case 'clearCurrent':
      void clearCurrentDraft();
      return;
    case 'refresh':
      void refreshStatus();
      return;
    default:
      break;
  }
}

/** 插入带患者+文书+时间的字，刷新后对照用 */
function insertCrashMark(): boolean {
  const slot = currentSlot.value;
  const stamp = new Date().toLocaleTimeString('zh-CN', { hour12: false });
  const text = `【${slot.patientName}-${slot.title} ${stamp}】`;
  const ok = editorRef.value?.insertPlainText?.(text) === true;
  log(`${slot.patientName}/${slot.title} 插入 ${text} ${ok ? '成功' : '失败'}`);
  return ok;
}

/** 记下崩溃原因后整页刷新 */
function reloadWithReason(reason: string) {
  persistActiveSlot();
  sessionStorage.setItem(CRASH_REASON_KEY, reason);
  log(`即将刷新：${reason}`);
  window.location.reload();
}

/** 按患者+文书找到槽 */
function findSlot(patientId: string, docCode: string): LabSlot | undefined {
  return slots.value.find(
    (row) => row.patientId === patientId && row.docCode === docCode,
  );
}

/**
 * 先卸当前编辑器再换槽，避免 docId watch 把 A 的稿迁到 B。
 * 刷新后第一次进某槽：问草稿。本页已经打开过的槽：用内存纸面，不再问。
 */
async function switchSlot(
  patientId: string,
  docCode: string,
  options?: { skipConfirm?: boolean; skipOffer?: boolean },
): Promise<boolean> {
  if (
    patientId === activePatientId.value &&
    docCode === activeDocCode.value &&
    mounted.value
  ) {
    return true;
  }
  if (!options?.skipConfirm && !(await confirmLeaveIfDirty())) return false;
  editorRef.value?.flushUrgent?.();
  await editorRef.value?.flushDraft?.();
  captureActivePaper();
  const target = findSlot(patientId, docCode);
  // 批量脚本不弹；刷新后第一次进该患者/文书要弹
  offerOnMount.value =
    !options?.skipOffer && target != null && !target.openedThisSession;
  mounted.value = false;
  await nextTick();
  activePatientId.value = patientId;
  activeDocCode.value = docCode;
  if (target) target.openedThisSession = true;
  persistActiveSlot();
  mountKey.value += 1;
  mounted.value = true;
  await nextTick();
  await refreshStatus();
  return true;
}

/** 点患者条：脏稿先问，离开后纸面仍留在该患者槽 */
async function onPickPatient(patientId: string) {
  if (busy.value) return;
  if (!(await switchSlot(patientId, activeDocCode.value))) return;
  log(`切到患者 ${currentSlot.value.patientName}`);
}

/** 卸载再挂，模拟住院切 Tab；先把纸面收回槽里，不能卸成空白 */
async function remountOnce() {
  captureActivePaper();
  offerOnMount.value = false;
  mounted.value = false;
  await nextTick();
  mountKey.value += 1;
  mounted.value = true;
  await nextTick();
  await refreshStatus();
}

/** 连开连关：不应越积越多、不应连弹 */
async function remountMany(times: number) {
  if (busy.value) return;
  busy.value = true;
  try {
    log(`开始连开连关 ${times} 次`);
    for (let i = 0; i < times; i += 1) {
      await remountOnce();
    }
    log(`连开连关结束：${statusText.value}`);
    ElMessage.success(`连开连关 ${times} 次完成`);
  } finally {
    busy.value = false;
  }
}

/** 只带入元数据，不应标脏、不应写草稿 */
async function applyDemoMeta() {
  const n = editorRef.value?.applyHostMetadata?.(DEMO_PATIENT_METADATA, true) ?? 0;
  await nextTick();
  await wait(700);
  await refreshStatus();
  log(`带入示例元数据 ${n} 槽：${statusText.value}`);
}

/** 插入一段字，模拟医生真改 */
async function typeSample() {
  insertCrashMark();
  await nextTick();
  await wait(400);
  await refreshStatus();
  log(`插入后状态：${statusText.value}`);
}

/** 立刻刷盘（切走场景，走异步 IDB） */
async function flushNow() {
  await editorRef.value?.flushDraft?.();
  await refreshStatus();
  log(`flush：${statusText.value}`);
}

/** 紧急同步落盘（刷新/退出同款） */
function flushUrgentNow() {
  editorRef.value?.flushUrgent?.();
  void refreshStatus().then(() => {
    log(`紧急落盘：${statusText.value}`);
  });
}

/** 走离开确认：干净应直接过，脏才弹 */
async function tryLeave() {
  await refreshStatus();
  const dirty = editorRef.value?.isDirty?.() === true;
  if (!dirty) {
    log('离开检查：干净，不应弹窗');
    ElMessage.success('干净，没有离开提示');
    return;
  }
  try {
    await ElMessageBox.confirm('当前有未保存的病历，是否离开？', '提示', {
      type: 'warning',
      confirmButtonText: '离开',
      cancelButtonText: '继续编辑',
    });
    log('离开检查：有脏稿，点了离开');
  } catch {
    log('离开检查：有脏稿，点了继续编辑');
  }
}

/** 改字后立刻刷新：不等防抖 */
async function typeThenReloadNow() {
  if (busy.value) return;
  insertCrashMark();
  await nextTick();
  reloadWithReason('插入后立刻刷新（不等防抖）');
}

/** 改字后等防抖再刷新 */
async function typeThenReloadAfterDebounce() {
  if (busy.value) return;
  insertCrashMark();
  await nextTick();
  log('等待 1.2s 让防抖落盘后再刷新');
  window.setTimeout(() => {
    reloadWithReason('插入后等防抖再刷新');
  }, 1200);
}

/** 模拟保存卡住后刷新 */
async function hangSaveThenReload() {
  if (busy.value) return;
  insertCrashMark();
  await nextTick();
  saveHang.value = true;
  log('模拟保存卡住：接口不返回，未 markSaved / 未清稿');
  ElMessage.warning('保存中（模拟卡住），即将刷新');
  window.setTimeout(() => {
    reloadWithReason('保存卡住后刷新');
  }, 600);
}

/** 模拟保存超时：失败后草稿仍在 */
async function simulateSaveTimeout() {
  if (busy.value) return;
  busy.value = true;
  try {
    insertCrashMark();
    await nextTick();
    editorRef.value?.flushUrgent?.();
    log('模拟保存请求发出，1.2s 后超时失败');
    await wait(1200);
    ElMessage.error('保存超时（模拟）');
    await refreshStatus();
    log(`超时后：草稿应仍在、纸面仍脏。${statusText.value}`);
  } finally {
    busy.value = false;
  }
}

/** 模拟保存成功：只清当前槽 */
async function simulateSaveSuccess() {
  if (busy.value) return;
  busy.value = true;
  try {
    await editorRef.value?.flushDraft?.();
    editorRef.value?.markSaved?.();
    await editorRef.value?.clearDraft?.();
    resetDraftOfferLockForTests();
    await refreshStatus();
    log(`保存成功（模拟当前槽）：${statusText.value}`);
    ElMessage.success('已模拟保存成功并清当前稿');
  } finally {
    busy.value = false;
  }
}

/** 模拟退出登录：紧急落盘后刷新 */
async function simulateLogoutReload() {
  if (busy.value) return;
  insertCrashMark();
  await nextTick();
  flushAllEmrDraftsUrgent();
  log('已走退出登录同款紧急落盘');
  reloadWithReason('模拟退出登录');
}

/** 模拟切走/锁屏 */
async function simulateHideTab() {
  editorRef.value?.flushUrgent?.();
  await refreshStatus();
  log(`模拟切走/锁屏：${statusText.value}`);
}

/** 三人各在入院记录写一笔并切走，六槽里应留下三份入院稿 */
async function writeAllPatientsAdmission() {
  if (busy.value) return;
  busy.value = true;
  try {
    log('三人各写入院记录…');
    for (const patient of LAB_PATIENTS) {
      await switchSlot(patient.id, 'admission', { skipConfirm: true, skipOffer: true });
      insertCrashMark();
      await nextTick();
      editorRef.value?.flushUrgent?.();
      await editorRef.value?.flushDraft?.();
    }
    await refreshStatus();
    const admission = roster.value.filter(
      (row) => row.docId.includes('-admission') && (row.idb || row.ls),
    );
    const progressHas = roster.value.some(
      (row) => row.docId.includes('-progress') && (row.idb || row.ls),
    );
    log(
      `入院稿 ${admission.length}/3` +
        `${progressHas ? '；病程不应被这次写入' : '；病程未动'}`,
    );
    if (admission.length === 3 && !roster.value.some((row) => row.mismatch)) {
      ElMessage.success('三人入院稿都在，未串台');
    } else {
      ElMessage.warning('三人入院稿数量或患者 id 不对，看日志和对照表');
    }
  } finally {
    busy.value = false;
  }
}

/** 当前患者两份文书各写一笔，切来切去不应覆盖另一份 */
async function writeTwoDocsForCurrentPatient() {
  if (busy.value) return;
  busy.value = true;
  try {
    const patientId = activePatientId.value;
    log(`${currentSlot.value.patientName} 两份文书各写一笔…`);
    for (const doc of LAB_DOCS) {
      await switchSlot(patientId, doc.code, { skipConfirm: true, skipOffer: true });
      insertCrashMark();
      await nextTick();
      editorRef.value?.flushUrgent?.();
      await editorRef.value?.flushDraft?.();
    }
    await refreshStatus();
    const mine = roster.value.filter(
      (row) => row.patientId === patientId && (row.idb || row.ls),
    );
    log(`${currentSlot.value.patientName} 本机稿 ${mine.length}/2`);
    if (mine.length === 2) {
      ElMessage.success('同一患者两份文书草稿都在');
    } else {
      ElMessage.warning('两份文书草稿不齐，看对照表');
    }
  } finally {
    busy.value = false;
  }
}

/** 张三写完切李四：李四不得弹出/带上张三的字 */
async function checkCrossPatient() {
  if (busy.value) return;
  busy.value = true;
  try {
    await switchSlot(LAB_PATIENTS[0].id, 'admission', { skipConfirm: true, skipOffer: true });
    insertCrashMark();
    await nextTick();
    editorRef.value?.flushUrgent?.();
    await editorRef.value?.flushDraft?.();
    const zhangMark = `${LAB_PATIENTS[0].name}-入院记录`;
    await switchSlot(LAB_PATIENTS[1].id, 'admission', { skipConfirm: true, skipOffer: true });
    await refreshStatus();
    const liDraft = await editorRef.value?.checkDraft?.();
    const liPaper = JSON.stringify(currentSlot.value.recordDoc ?? '');
    const draftText = JSON.stringify(liDraft?.content ?? '');
    const leakedToPaper = liPaper.includes(zhangMark);
    const leakedToDraft = draftText.includes(zhangMark);
    if (leakedToPaper || leakedToDraft) {
      log(`串台失败：李四纸面/草稿里出现了「${zhangMark}」`);
      ElMessage.error('串台了：李四拿到了张三的稿');
      return;
    }
    if (liDraft?.patientId && liDraft.patientId !== LAB_PATIENTS[1].id) {
      log(`串台失败：李四槽读到患者 ${liDraft.patientId}`);
      ElMessage.error('串台了：草稿 patientId 不是李四');
      return;
    }
    log('串台检查通过：李四看不到张三的入院稿');
    ElMessage.success('串台检查通过');
  } finally {
    busy.value = false;
  }
}

/** 三人两份都写一笔再刷新，回来对照表应仍是 6 条 */
async function writeAllThenReload() {
  if (busy.value) return;
  busy.value = true;
  try {
    log('六槽各写一笔后刷新…');
    for (const patient of LAB_PATIENTS) {
      for (const doc of LAB_DOCS) {
        await switchSlot(patient.id, doc.code, { skipConfirm: true, skipOffer: true });
        insertCrashMark();
        await nextTick();
        editorRef.value?.flushUrgent?.();
        await editorRef.value?.flushDraft?.();
      }
    }
    flushAllEmrDraftsUrgent();
    await refreshStatus();
    log(`刷新前压测稿 ${labDraftCount.value}/6`);
    busy.value = false;
    reloadWithReason('多患者多草稿后刷新');
  } finally {
    busy.value = false;
  }
}

/** 手动问一次当前槽草稿 */
async function offerDraft() {
  await editorRef.value?.maybeOfferLocalDraft?.();
  await refreshStatus();
  log(`手动询问草稿：${statusText.value}`);
}

/** 清当前槽本机稿 */
async function clearCurrentDraft() {
  await editorRef.value?.clearDraft?.();
  resetDraftOfferLockForTests();
  await refreshStatus();
  log(`已清当前槽本机稿：${statusText.value}`);
}

/** 清全部压测稿（含旧单 key），不动其它业务草稿 */
async function clearAllLabDrafts() {
  if (busy.value) return;
  busy.value = true;
  try {
    await editorRef.value?.clearDraft?.();
    const all = await listEmrCanvasDrafts();
    for (const row of all) {
      if (!isLabDocId(row.docId)) continue;
      await deleteEmrCanvasDraft(row.docId);
      deleteEmrCanvasDraftBackup(row.docId);
    }
    for (const slot of slots.value) {
      deleteEmrCanvasDraftBackup(slot.docId);
    }
    deleteEmrCanvasDraftBackup(LEGACY_LAB_DOC_ID);
    resetDraftOfferLockForTests();
    await refreshStatus();
    log(`已清空压测稿，库内还剩 ${draftCount.value} 条`);
    ElMessage.success('压测稿已清空');
  } finally {
    busy.value = false;
  }
}

/** 重置当前槽纸面为初始模板 */
async function resetPaper() {
  const slot = currentSlot.value;
  slot.recordDoc = buildLabPaper(slot.patientName, slot.title);
  mountKey.value += 1;
  await nextTick();
  editorRef.value?.markSaved?.();
  await refreshStatus();
  log(`纸面已重置：${statusText.value}`);
}

/** 把当前槽纸面写回 slots，供 v-model 使用 */
function onEditorUpdate(doc: EmrStationDoc) {
  currentSlot.value.recordDoc = doc;
}

onMounted(() => {
  persistActiveSlot();
  currentSlot.value.openedThisSession = true;
  if (crashReasonOnLoad) {
    sessionStorage.removeItem(CRASH_REASON_KEY);
    log(
      `刷新后回来，原因：${crashReasonOnLoad}。当前 ${currentSlot.value.patientName}/${currentSlot.value.title}，应问草稿`,
    );
    ElMessage.success(`已从「${crashReasonOnLoad}」回来，看是否问草稿`);
  } else {
    log(
      `打开 ${currentSlot.value.patientName}/${currentSlot.value.title}，有本机稿应弹出恢复`,
    );
  }
  void refreshStatus();
});

onBeforeUnmount(() => {
  resetDraftOfferLockForTests();
});
</script>

<template>
  <div class="emr-ddl">
    <StationTriPaneLayout
      :show-footer="false"
      left-track="280px"
      left-track-lg="280px"
      right-track="280px"
      right-track-lg="280px"
      center-track="minmax(0, 1fr)"
    >
      <template #left>
        <div class="emr-ddl__pane">
          <div class="emr-ddl__pane-hd">
            <SectionTitle title="压测槽" />
            <span class="emr-ddl__count">{{ labDraftCount }}/6</span>
          </div>
          <div class="emr-ddl__queue" aria-label="患者文书槽">
            <section
              v-for="group in slotGroups"
              :key="group.patient.id"
              class="emr-ddl__group"
            >
              <button
                type="button"
                class="emr-ddl__patient"
                :class="{ 'is-on': group.patient.id === activePatientId }"
                :disabled="busy"
                @click="void onPickPatient(group.patient.id)"
              >
                {{ group.patient.name }}
              </button>
              <button
                v-for="item in group.docs"
                :key="item.slot.docId"
                type="button"
                class="emr-ddl__doc"
                :class="{
                  'is-on': isActiveSlot(item.slot.patientId, item.slot.docCode),
                  'is-bad': item.roster?.mismatch,
                }"
                :disabled="busy"
                @click="void onPickRosterCell(item.slot.patientId, item.slot.docCode)"
              >
                <span>{{ item.slot.title }}</span>
                <ElTag
                  v-if="item.roster?.idb || item.roster?.ls || item.roster?.mismatch"
                  :type="slotDraftTagType(item.roster)"
                  effect="light"
                >
                  {{ slotDraftLabel(item.roster) }}
                </ElTag>
                <span v-else class="emr-ddl__none">无稿</span>
              </button>
            </section>
          </div>
          <dl class="emr-ddl__kv" aria-label="当前槽状态">
            <div>
              <dt>改动</dt>
              <dd>
                <ElTag :type="dirtyFlag ? 'warning' : 'success'" effect="light">
                  {{ dirtyFlag ? '有改动' : '无改动' }}
                </ElTag>
              </dd>
            </div>
            <div>
              <dt>草稿</dt>
              <dd>{{ draftStatus }}</dd>
            </div>
            <div>
              <dt>内存</dt>
              <dd>{{ formatTs(draftSavedAt) }}</dd>
            </div>
            <div>
              <dt>落盘</dt>
              <dd>{{ formatTs(currentRosterRow?.updatedAt ?? null) }}</dd>
            </div>
            <div>
              <dt>库内</dt>
              <dd>{{ draftCount }}</dd>
            </div>
          </dl>
        </div>
      </template>

      <template #center>
        <div class="emr-ddl__center">
          <header class="emr-ddl__center-hd">
            <div class="emr-ddl__subject">
              <span>{{ currentSlot.patientName }}</span>
              <span class="emr-ddl__dot">·</span>
              <span>{{ currentSlot.title }}</span>
              <ElTag v-if="currentHasDraft" type="success" effect="light">
                已有本机稿
              </ElTag>
            </div>
            <ElAlert
              v-if="saveHang"
              type="error"
              :closable="false"
              title="保存卡住中，草稿不得被清掉"
            />
            <div class="emr-ddl__toolbar" aria-label="压测动作">
              <div class="emr-ddl__toolbar-main">
                <ElButton
                  type="primary"
                  :disabled="busy"
                  @click="void writeAllPatientsAdmission()"
                >
                  三人各写入院记录
                </ElButton>
                <ElButton :disabled="busy" @click="void typeThenReloadNow()">
                  插入后立刻刷新
                </ElButton>
                <ElButton :disabled="busy" @click="void offerDraft()">
                  问当前草稿
                </ElButton>
                <ElDropdown trigger="click" :disabled="busy" @command="onMoreCommand">
                  <ElButton :disabled="busy">更多</ElButton>
                  <template #dropdown>
                    <ElDropdownMenu>
                      <ElDropdownItem disabled>多人草稿</ElDropdownItem>
                      <ElDropdownItem command="cross">切患者串台检查</ElDropdownItem>
                      <ElDropdownItem command="writeTwo">当前患者两份都写</ElDropdownItem>
                      <ElDropdownItem command="writeAllReload">六槽写完再刷新</ElDropdownItem>
                      <ElDropdownItem command="clearAll">清空全部压测稿</ElDropdownItem>
                      <ElDropdownItem divided disabled>崩溃保活</ElDropdownItem>
                      <ElDropdownItem command="reloadDebounce">
                        插入后等落盘再刷新
                      </ElDropdownItem>
                      <ElDropdownItem command="hangSave">保存卡住后刷新</ElDropdownItem>
                      <ElDropdownItem command="timeout">模拟接口超时</ElDropdownItem>
                      <ElDropdownItem command="logout">模拟退出登录</ElDropdownItem>
                      <ElDropdownItem command="hide">模拟切走/锁屏</ElDropdownItem>
                      <ElDropdownItem command="saveOk">模拟保存成功</ElDropdownItem>
                      <ElDropdownItem divided disabled>脏标记</ElDropdownItem>
                      <ElDropdownItem command="type">插入一段字</ElDropdownItem>
                      <ElDropdownItem command="leave">模拟离开</ElDropdownItem>
                      <ElDropdownItem command="meta">带入元数据</ElDropdownItem>
                      <ElDropdownItem command="remount10">连开连关 10 次</ElDropdownItem>
                      <ElDropdownItem command="remount1">卸载再挂</ElDropdownItem>
                      <ElDropdownItem divided disabled>落盘清理</ElDropdownItem>
                      <ElDropdownItem command="flush">立刻 flush（IDB）</ElDropdownItem>
                      <ElDropdownItem command="urgent">紧急落盘（LS）</ElDropdownItem>
                      <ElDropdownItem command="resetPaper">重置纸面</ElDropdownItem>
                      <ElDropdownItem command="clearCurrent">清空当前稿</ElDropdownItem>
                    </ElDropdownMenu>
                  </template>
                </ElDropdown>
              </div>
              <ElButton :disabled="busy" @click="void refreshStatus()">刷新状态</ElButton>
            </div>
          </header>
          <div class="emr-ddl__editor">
            <CanvasStationEditor
              v-if="mounted"
              :key="`${mountKey}-${currentSlot.docId}`"
              ref="editorRef"
              :model-value="currentSlot.recordDoc"
              :doc-id="currentSlot.docId"
              :draft-patient-id="currentSlot.patientId"
              :draft-encounter-id="currentSlot.encounterId"
              :auto-offer-local-draft="offerOnMount"
              :metadata-values="DEMO_PATIENT_METADATA"
              @update:model-value="onEditorUpdate"
              @change="void refreshStatus()"
            />
          </div>
        </div>
      </template>

      <template #right>
        <aside class="emr-ddl__pane" aria-label="压测日志">
          <div class="emr-ddl__pane-hd">
            <SectionTitle title="压测日志" />
          </div>
          <div class="emr-ddl__log">
            <p v-if="!logs.length" class="emr-ddl__empty">
              先点「三人各写入院记录」，左侧入院记录应变为有稿。
            </p>
            <p
              v-for="(line, idx) in logs"
              :key="`${idx}-${line}`"
              class="emr-ddl__row"
            >
              {{ line }}
            </p>
          </div>
        </aside>
      </template>
    </StationTriPaneLayout>
  </div>
</template>
