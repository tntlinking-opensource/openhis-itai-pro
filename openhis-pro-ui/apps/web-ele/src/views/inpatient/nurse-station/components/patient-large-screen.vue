<script setup lang="ts">
import type { PatientItem } from '../types';
import type { OperationTab } from '../workbench-tab.config';

import { computed, onMounted, onUnmounted, ref, watch } from 'vue';

import { getPaymentTypeTagStyles } from '@zxplat/utils';
import dayjs from 'dayjs';

import { formatInsutype, formatInsutypeCashierLabel } from '#/chs/constants/reconciliation';
import { calcInpatientStayDays } from '#/utils/inpatient/calc-inpatient-stay-days';
import { formatMoneyYuan } from '#/utils/format/money-scale';

import {
  encounterStatusToNurseStationLabel,
  isPatientAdmittedToday,
} from '../services/map-inpatient-nurse-station-api';
import { doesNurseStationTabRequireBed, OPERATION_TAB } from '../workbench-tab.config';
import {
  formatNurseStationAccountBalance,
  isNurseStationBedUnassigned,
  resolveNurseStationPatientStatusTone,
} from './nurse-station-module-patient.types';

defineOptions({
  name: 'InpatientNurseStationPatientLargeScreen',
});

/** 大屏快捷入口：业务页签，或打开患者体征卡 */
interface LargeScreenShortcut {
  key: string;
  label: string;
  title: string;
  /** 业务页签；与 action 二选一 */
  tab?: OperationTab;
  /** 非页签动作：打开患者体征卡弹窗 */
  action?: 'detail';
}

type BoardFilter = 'all' | 'pending-audit' | 'pending-execute' | 'today';
type BoardSort = 'bed' | 'day' | 'name';

interface HouseFilterOption {
  count: number;
  key: string;
  /** 完整文案（悬浮提示） */
  label: string;
  /** 芯片短文案（房号） */
  shortLabel: string;
}

interface HouseFloorGroup {
  floorKey: string;
  floorLabel: string;
  items: HouseFilterOption[];
}

const WEEKDAY_LABELS = ['日', '一', '二', '三', '四', '五', '六'] as const;

/** 卡片右键快捷入口（护理高频优先） */
const SHORTCUTS: LargeScreenShortcut[] = [
  { key: 'audit', label: '医嘱校对', title: '医嘱校对', tab: OPERATION_TAB.ORDER_AUDIT },
  { key: 'execute', label: '医嘱执行', title: '医嘱执行', tab: OPERATION_TAB.ORDER_EXECUTE },
  { key: 'detail', label: '详细信息', title: '患者详细信息（体征卡）', action: 'detail' },
  { key: 'temp', label: '体温单', title: '体温单', tab: OPERATION_TAB.TEMPERATURE_SHEET },
  { key: 'transfer', label: '入出转', title: '入出转管理', tab: OPERATION_TAB.IN_OUT_TRANSFER },
  { key: 'fee', label: '费用明细', title: '费用明细', tab: OPERATION_TAB.COST_DETAILS },
];

/** 右键菜单：跟随鼠标定位 */
const contextMenuVisible = ref(false);
const contextMenuX = ref(0);
const contextMenuY = ref(0);
const contextMenuPatient = ref<null | PatientItem>(null);

interface Props {
  /** 是否展开大屏 */
  modelValue?: boolean;
  /** 与左侧队列搜索框同步的关键词 */
  keyword?: string;
  /** 与左侧队列同源的患者列表 */
  patients?: PatientItem[];
  /** 总人数（与队列顶栏统计一致） */
  totalPatientCount?: number;
  /** 待校对数 */
  pendingAuditCount?: number;
  /** 待执行数 */
  pendingExecuteCount?: number;
  /** 病区 id → 名称 */
  regionNameById?: Record<string, string>;
  /** 病房 id → 名称 */
  wardNameById?: Record<string, string>;
  /** 已出院结算只读模式：不可选中 */
  recallListMode?: boolean;
  /** 上层弹窗打开时不响应 Esc 收起（避免关掉大屏） */
  blockEscape?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: false,
  keyword: '',
  patients: () => [],
  totalPatientCount: 0,
  pendingAuditCount: 0,
  pendingExecuteCount: 0,
  regionNameById: () => ({}),
  wardNameById: () => ({}),
  recallListMode: false,
  blockEscape: false,
});

const emit = defineEmits<{
  'update:modelValue': [value: boolean];
  /** 与左侧队列搜索框双向同步 */
  'update:keyword': [value: string];
  refresh: [];
  select: [payload: { patientId: string }];
  shortcut: [payload: { patientId: string; tab: OperationTab }];
  /** 打开患者体征卡（详细信息） */
  'open-detail': [payload: { patientId: string }];
  /** 卡片勾选：同步左侧队列多选 */
  'toggle-select': [payload: { patientId: string; selected: boolean }];
  /** 全选/取消全选当前大屏展示列表 */
  'select-all': [payload: { patientIds: string[]; selected: boolean }];
}>();

const clockTime = ref('--:--');
const clockDate = ref('----');
/** 与左侧「姓名/病区/床号」搜索同源；本地再按诊断/医护收窄当前列表 */
const searchKeyword = computed({
  get: () => props.keyword,
  set: (value: string) => emit('update:keyword', value),
});
const boardFilter = ref<BoardFilter>('all');
/** 病房多选：空数组 = 不限；仅有患者的病房出现在选项里 */
const selectedHouseKeys = ref<string[]>([]);
const boardSort = ref<BoardSort>('bed');
let clockTimer: null | ReturnType<typeof setInterval> = null;

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
});

const organizationName = computed(() => {
  for (const row of props.patients) {
    const name = (row.organizationName ?? '').trim();
    if (name) {
      return name;
    }
  }
  for (const row of props.patients) {
    const ward = resolveRegionName(row);
    if (ward && ward !== '—') {
      return ward;
    }
  }
  return '住院护士站';
});

const filterItems = computed(() => [
  { key: 'all' as const, label: '全部', count: props.patients.length },
  {
    key: 'today' as const,
    label: '今日入院',
    count: props.patients.filter((row) => isPatientAdmittedToday(row)).length,
  },
  {
    key: 'pending-audit' as const,
    label: '待校对',
    count: props.patients.filter((row) => row.pendingAudit > 0).length,
  },
  {
    key: 'pending-execute' as const,
    label: '待执行',
    count: props.patients.filter((row) => row.pendingExecute > 0).length,
  },
]);

/** 当前队列里有患者的病房（无患者不进筛选） */
const houseOptions = computed<HouseFilterOption[]>(() => {
  const countByKey = new Map<string, number>();
  for (const row of props.patients) {
    const key = resolveHouseGroupKey(row);
    countByKey.set(key, (countByKey.get(key) ?? 0) + 1);
  }
  return [...countByKey.entries()]
    .sort((a, b) => compareHouseGroupKey(a[0], b[0]))
    .map(([key, count]) => ({
      key,
      count,
      label: formatHouseFilterLabel(key),
      shortLabel: formatHouseChipLabel(key),
    }));
});

/** 按楼层分组病房，便于扫视 */
const houseFloorGroups = computed<HouseFloorGroup[]>(() => {
  const groups = new Map<string, HouseFilterOption[]>();
  for (const item of houseOptions.value) {
    const floorKey = resolveHouseFloorKey(item.key);
    const list = groups.get(floorKey) ?? [];
    list.push(item);
    groups.set(floorKey, list);
  }
  return [...groups.entries()]
    .sort((a, b) => compareHouseFloorKey(a[0], b[0]))
    .map(([floorKey, items]) => ({
      floorKey,
      floorLabel: formatHouseFloorLabel(floorKey),
      items,
    }));
});

const displayPatients = computed(() => {
  const keyword = searchKeyword.value.trim().toLowerCase();
  const houseKeys = selectedHouseKeys.value;
  const filtered = props.patients.filter((row) => {
    if (!matchBoardFilter(row)) {
      return false;
    }
    if (houseKeys.length > 0 && !houseKeys.includes(resolveHouseGroupKey(row))) {
      return false;
    }
    if (!keyword) {
      return true;
    }
    return buildSearchHaystack(row).includes(keyword);
  });
  return filtered.sort((a, b) => comparePatients(a, b));
});

/** 当前展示列表是否已全部勾选 */
const allDisplaySelected = computed(() => {
  const list = displayPatients.value;
  if (list.length === 0 || props.recallListMode) {
    return false;
  }
  return list.every((row) => row.selected);
});

/** 当前展示列表是否部分勾选 */
const displaySelectIndeterminate = computed(() => {
  const list = displayPatients.value;
  if (list.length === 0 || props.recallListMode) {
    return false;
  }
  let selectedCount = 0;
  for (const row of list) {
    if (row.selected) {
      selectedCount += 1;
    }
  }
  return selectedCount > 0 && selectedCount < list.length;
});

const emptyText = computed(() => {
  if (props.patients.length === 0) {
    return '暂无在院患者';
  }
  return '未找到匹配的患者';
});

/** 选中病房从队列消失时剔除无效项 */
watch(houseOptions, (options) => {
  if (selectedHouseKeys.value.length === 0) {
    return;
  }
  const valid = new Set(options.map((item) => item.key));
  selectedHouseKeys.value = selectedHouseKeys.value.filter((key) => valid.has(key));
});

watch(visible, (open) => {
  if (open) {
    startClock();
    return;
  }
  stopClock();
});

/** 本地筛选是否命中该行 */
function matchBoardFilter(row: PatientItem): boolean {
  if (boardFilter.value === 'today') {
    return isPatientAdmittedToday(row);
  }
  if (boardFilter.value === 'pending-audit') {
    return row.pendingAudit > 0;
  }
  if (boardFilter.value === 'pending-execute') {
    return row.pendingExecute > 0;
  }
  return true;
}

/** 本地检索字段：床号、姓名、诊断、医护、住院号、费用性质、险种 */
function buildSearchHaystack(row: PatientItem): string {
  return [
    row.bedNo,
    row.name,
    row.diagnosis,
    ...(row.diagnosisList ?? []),
    row.attendingDoctorName,
    row.primaryNurseName,
    row.encounterBusNo,
    formatFeeNature(row),
    formatInsutypeChip(row),
    formatInsutypeTitle(row),
  ]
    .map((item) => (item ?? '').trim().toLowerCase())
    .filter(Boolean)
    .join(' ');
}

/** 病房分组键：优先 houseName；无病房时回落床号前缀；否则未分床 */
function resolveHouseGroupKey(row: PatientItem): string {
  const house = resolveHouseName(row);
  if (house && house !== '—') {
    return house;
  }
  const bedRaw = (row.bedNo ?? '').trim();
  if (bedRaw) {
    const prefix = bedRaw.match(/^(\d+)/)?.[1];
    if (prefix) {
      return prefix;
    }
    return bedRaw;
  }
  return '未分床';
}

/** 病房筛选项完整文案（悬浮） */
function formatHouseFilterLabel(key: string): string {
  if (key === '未分床') {
    return '未分床';
  }
  if (/^\d+$/.test(key)) {
    return `${key} 病房`;
  }
  if (key.includes('房') || key.includes('室')) {
    return key;
  }
  return `${key} 病房`;
}

/** 病房芯片短文案：纯数字房号只显示号，去掉「病房」后缀 */
function formatHouseChipLabel(key: string): string {
  if (key === '未分床') {
    return '未分床';
  }
  const trimmed = key.trim();
  if (/^\d+$/.test(trimmed)) {
    return trimmed;
  }
  const stripped = trimmed.replace(/\s*病房\s*$/u, '').trim();
  return stripped || trimmed;
}

/** 病房所属楼层键：402→4；1102→11；未分床/无数字单独归组 */
function resolveHouseFloorKey(houseKey: string): string {
  if (houseKey === '未分床') {
    return '未分床';
  }
  const digits = houseKey.match(/(\d+)/u)?.[1];
  if (!digits) {
    return '其他';
  }
  if (digits.length >= 3) {
    return digits.slice(0, -2);
  }
  if (digits.length === 2) {
    return digits.slice(0, 1);
  }
  return digits;
}

/** 楼层展示文案 */
function formatHouseFloorLabel(floorKey: string): string {
  if (floorKey === '未分床') {
    return '未分床';
  }
  if (floorKey === '其他') {
    return '其他';
  }
  if (/^\d+$/u.test(floorKey)) {
    return `${floorKey}F`;
  }
  return floorKey;
}

/** 楼层排序：未分床/其他置后，其余按数字 */
function compareHouseFloorKey(a: string, b: string): number {
  const rank = (key: string): number => {
    if (key === '未分床') return 2;
    if (key === '其他') return 1;
    return 0;
  };
  const rankDiff = rank(a) - rank(b);
  if (rankDiff !== 0) {
    return rankDiff;
  }
  return a.localeCompare(b, 'zh-CN', { numeric: true });
}

/** 病房选项排序：未分床置后，其余按房号数字优先 */
function compareHouseGroupKey(a: string, b: string): number {
  if (a === '未分床' && b !== '未分床') return 1;
  if (b === '未分床' && a !== '未分床') return -1;
  return a.localeCompare(b, 'zh-CN', { numeric: true });
}

/** 清除病房筛选 */
function clearHouseFilter() {
  selectedHouseKeys.value = [];
}

/** 按当前排序规则比较两名患者 */
function comparePatients(a: PatientItem, b: PatientItem): number {
  if (boardSort.value === 'name') {
    return (a.name ?? '').localeCompare(b.name ?? '', 'zh-CN');
  }
  if (boardSort.value === 'day') {
    return resolveInpatientDays(b) - resolveInpatientDays(a);
  }
  return compareByBedThenName(a, b);
}

/** 床号优先、未分床置后，其次姓名 */
function compareByBedThenName(a: PatientItem, b: PatientItem): number {
  const bedA = (a.bedNo ?? '').trim();
  const bedB = (b.bedNo ?? '').trim();
  if (!bedA && bedB) return 1;
  if (bedA && !bedB) return -1;
  if (bedA !== bedB) {
    return bedA.localeCompare(bedB, 'zh-CN', { numeric: true });
  }
  return (a.name ?? '').localeCompare(b.name ?? '', 'zh-CN');
}

/** 刷新时钟文案 */
function tickClock() {
  const now = dayjs();
  clockTime.value = now.format('HH:mm');
  clockDate.value = `${now.format('YYYY年M月D日')} 周${WEEKDAY_LABELS[now.day()]}`;
}

/** 启动时钟定时器 */
function startClock() {
  tickClock();
  if (clockTimer) {
    clearInterval(clockTimer);
  }
  clockTimer = setInterval(tickClock, 10_000);
}

/** 停止时钟定时器 */
function stopClock() {
  if (clockTimer) {
    clearInterval(clockTimer);
    clockTimer = null;
  }
}

/** 收起大屏 */
function handleClose() {
  closeContextMenu();
  visible.value = false;
}

/** 触发队列刷新 */
function handleRefresh() {
  emit('refresh');
}

/** 切换本地筛选 */
function changeBoardFilter(value: BoardFilter) {
  boardFilter.value = value;
}

/** Esc：有右键菜单先关菜单，否则收起大屏（体征卡等上层弹窗打开时让位） */
function handleKeydown(event: KeyboardEvent) {
  if (event.key !== 'Escape' || !visible.value || props.blockEscape) {
    return;
  }
  event.preventDefault();
  if (contextMenuVisible.value) {
    closeContextMenu();
    return;
  }
  handleClose();
}

/** 点击患者卡：选中并回到业务区 */
function handleCardClick(row: PatientItem) {
  if (props.recallListMode) {
    return;
  }
  closeContextMenu();
  emit('select', { patientId: row.id });
}

/** 关闭卡片右键菜单 */
function closeContextMenu() {
  contextMenuVisible.value = false;
  contextMenuPatient.value = null;
}

/** 定位右键菜单，避免贴边溢出 */
function positionContextMenu(event: MouseEvent) {
  const menuWidth = 168;
  const menuHeight = 28 * SHORTCUTS.length + 16;
  const pad = 8;
  const maxX = window.innerWidth - menuWidth - pad;
  const maxY = window.innerHeight - menuHeight - pad;
  contextMenuX.value = Math.max(pad, Math.min(event.clientX, maxX));
  contextMenuY.value = Math.max(pad, Math.min(event.clientY, maxY));
}

/** 卡片右键：打开快捷入口菜单 */
function handleCardContextmenu(row: PatientItem, event: MouseEvent) {
  if (props.recallListMode) {
    return;
  }
  event.preventDefault();
  event.stopPropagation();
  contextMenuPatient.value = row;
  positionContextMenu(event);
  contextMenuVisible.value = true;
}

/** 右键菜单项：页签切换或打开体征卡 */
function runContextShortcut(item: LargeScreenShortcut) {
  const patient = contextMenuPatient.value;
  if (!patient || isShortcutDisabled(patient, item)) {
    return;
  }
  closeContextMenu();
  if (item.action === 'detail') {
    emit('open-detail', { patientId: patient.id });
    return;
  }
  if (!item.tab) {
    return;
  }
  emit('shortcut', { patientId: patient.id, tab: item.tab });
}

/** 点击菜单外 / 滚动关闭右键菜单（Esc 由 handleKeydown 统一处理） */
function onContextMenuGlobalEvent(event: Event) {
  if (!contextMenuVisible.value || event.type !== 'mousedown') {
    return;
  }
  const target = event.target;
  if (target instanceof Element && target.closest('.nurse-ls-context-menu')) {
    return;
  }
  closeContextMenu();
}

/** 卡片勾选：多选同步，不收起大屏 */
function handleCardCheckChange(row: PatientItem, event: Event) {
  event.stopPropagation();
  if (props.recallListMode) {
    return;
  }
  const checked = (event.target as HTMLInputElement).checked;
  emit('toggle-select', { patientId: row.id, selected: checked });
}

/** 全选/取消全选当前大屏展示列表 */
function handleSelectAllChange(event: Event) {
  if (props.recallListMode) {
    return;
  }
  const checked = (event.target as HTMLInputElement).checked;
  emit('select-all', {
    patientIds: displayPatients.value.map((row) => row.id),
    selected: checked,
  });
}

/** 未分床时除入出转、详细信息外快捷入口禁用 */
function isShortcutDisabled(row: PatientItem, item: LargeScreenShortcut): boolean {
  if (props.recallListMode) {
    return true;
  }
  if (item.action === 'detail') {
    return false;
  }
  if (!item.tab) {
    return true;
  }
  return isNurseStationBedUnassigned(row.bedNo) && doesNurseStationTabRequireBed(item.tab);
}

/** 快捷入口 title：未分床提示先分床 */
function resolveShortcutTitle(row: PatientItem, item: LargeScreenShortcut): string {
  if (isShortcutDisabled(row, item)) {
    return '请先完成分床后再使用该功能';
  }
  return item.title;
}

/** 床号徽章文案 */
function formatBedLabel(row: PatientItem): string {
  const bedRaw = (row.bedNo ?? '').trim();
  if (!bedRaw) {
    return '未分床';
  }
  return bedRaw.includes('床') ? bedRaw : `${bedRaw} 床`;
}

/** 卡片状态点：今日入院 / 未分床 / 普通 */
function resolveCardStatus(row: PatientItem): 'new' | 'normal' | 'postop' {
  if (isNurseStationBedUnassigned(row.bedNo)) {
    return 'postop';
  }
  if (isPatientAdmittedToday(row)) {
    return 'new';
  }
  return 'normal';
}

/** 是否女性（头像配色） */
function isFemalePatient(row: PatientItem): boolean {
  const text = (row.gender ?? '').trim();
  return text.includes('女');
}

/** 性别 · 年龄 */
function formatGenderAge(row: PatientItem): string {
  const gender = (row.gender ?? '').trim();
  const ageText = (row.ageText ?? '').trim();
  const age =
    ageText || (row.age > 0 ? (String(row.age).includes('岁') ? String(row.age) : `${row.age} 岁`) : '');
  if (gender && age) {
    return `${gender} · ${age.includes('岁') ? age : `${age} 岁`}`;
  }
  return gender || age || '—';
}

/** 诊断摘要（首条，带 [主] 前缀） */
function formatDiagnosis(row: PatientItem): string {
  let raw = '';
  if (row.diagnosisList?.length) {
    raw = row.diagnosisList.map((line) => line.trim()).find(Boolean) ?? '';
  }
  if (!raw) {
    raw = (row.diagnosis ?? '').trim();
  }
  if (!raw || raw === '—') {
    return '暂无诊断';
  }
  if (raw.startsWith('[主]') || raw.startsWith('【主】')) {
    return raw;
  }
  return `[主]${raw}`;
}

/** 余额是否负值（红字） */
function isBalanceNegative(row: PatientItem): boolean {
  const raw = row.availableBalance ?? row.accountBalance;
  if (raw == null || raw === '') {
    return false;
  }
  const num = Number(raw);
  return Number.isFinite(num) && num < 0;
}

/** 在院状态展示文案 */
function formatEncounterStatusLabel(row: PatientItem): string {
  return encounterStatusToNurseStationLabel(row.statusEnum, row.statusEnumText);
}

/** 在院状态色调 */
function resolveEncounterStatusTone(row: PatientItem) {
  return resolveNurseStationPatientStatusTone(row.statusEnum);
}

/** 责任护士优先，缺省回落主治医生 */
function formatPrimaryStaff(row: PatientItem): string {
  const nurse = (row.primaryNurseName ?? '').trim();
  if (nurse) {
    return nurse;
  }
  return (row.attendingDoctorName ?? '').trim() || '—';
}

/** 护理级别 */
function formatNursingLevel(row: PatientItem): string {
  return (row.level ?? '').trim() || '—';
}

/** 住院号 */
function formatEncounterBusNo(row: PatientItem): string {
  return (row.encounterBusNo ?? '').trim() || '—';
}

/** 费用性质（合同名；缺失回落自费） */
function formatFeeNature(row: PatientItem): string {
  const fee = (row.feeType ?? '').trim();
  if (!fee || fee === '—') {
    return '自费';
  }
  return fee;
}

/** 费用性质胶囊配色 */
function feeNatureTagStyle(row: PatientItem): Record<string, string> {
  const styles = getPaymentTypeTagStyles(formatFeeNature(row));
  return {
    backgroundColor: styles.bgColor,
    color: styles.textColor,
  };
}

/** 险种类别：职工医保 / 居民医保；未知码不展示 */
function formatInsutypeChip(row: PatientItem): string {
  return formatInsutypeCashierLabel(row.insutype);
}

/** 险种完整名（悬浮提示） */
function formatInsutypeTitle(row: PatientItem): string {
  const full = formatInsutype(row.insutype);
  return full && full !== '—' ? full : '';
}

/** 余额 */
function formatBalance(row: PatientItem): string {
  return formatNurseStationAccountBalance(row);
}

/** 预交金（优先 prepayNetBalance，回落 paidAmount） */
function formatPrepayAmount(row: PatientItem): string {
  const raw = row.prepayNetBalance ?? row.paidAmount;
  if (raw == null || raw === '') {
    return '—';
  }
  const num = Number(raw);
  if (Number.isFinite(num)) {
    return formatMoneyYuan(num);
  }
  return String(raw);
}

/**
 * 解析住院天数数值（无入院时间按 0，供排序；与后端计算器同口径）。
 */
function resolveInpatientDays(row: PatientItem): number {
  const days = calcInpatientStayDays(row.admissionTime ?? row.startTime, row.endTime);
  if (days == null) {
    return 0;
  }
  return days;
}

/** 住院时长展示文案（即进不计出）。 */
function formatInpatientDays(row: PatientItem): string {
  const days = resolveInpatientDays(row);
  if (days <= 0) {
    return '—';
  }
  return `${days} 天`;
}

/** 病区名称：优先读模型，再回退 id 反查 */
function resolveRegionName(row: PatientItem): string {
  const fromDto = (row.wardName ?? '').trim();
  if (fromDto) {
    return fromDto;
  }
  return props.regionNameById[row.regionId] || '—';
}

/** 病房名称：优先读模型，再回退 id 反查 */
function resolveHouseName(row: PatientItem): string {
  const fromDto = (row.houseName ?? '').trim();
  if (fromDto) {
    return fromDto;
  }
  return props.wardNameById[row.wardId] || '—';
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown);
  document.addEventListener('mousedown', onContextMenuGlobalEvent, true);
  document.addEventListener('scroll', closeContextMenu, true);
  if (visible.value) {
    startClock();
  }
});

onUnmounted(() => {
  window.removeEventListener('keydown', handleKeydown);
  document.removeEventListener('mousedown', onContextMenuGlobalEvent, true);
  document.removeEventListener('scroll', closeContextMenu, true);
  stopClock();
});
</script>

<template>
  <Transition name="nurse-ls-fade">
    <div v-if="visible" class="nurse-ls" role="dialog" aria-modal="true" aria-label="在院患者大屏">
      <header class="topbar">
        <div class="brand">
          <div class="logo">护</div>
          <div class="brand-t">
            <h1>{{ organizationName }}</h1>
            <p>住院护士站 · 患者大屏</p>
          </div>
        </div>
        <div class="top-meta">
          <span class="meta-pill">
            <i class="dot"></i>
            在屏 <b>{{ displayPatients.length }}</b>
          </span>
          <span class="meta-pill meta-pill--audit">
            待校对 <b>{{ pendingAuditCount }}</b>
          </span>
          <span class="meta-pill meta-pill--execute">
            待执行 <b>{{ pendingExecuteCount }}</b>
          </span>
        </div>
        <div class="top-actions">
          <div class="clock">
            <div class="t">{{ clockTime }}</div>
            <div class="d">{{ clockDate }}</div>
          </div>
          <button type="button" class="icon-btn" title="刷新队列" @click="handleRefresh">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M21 12a9 9 0 1 1-2.2-5.8" />
              <path d="M21 3v6h-6" />
            </svg>
          </button>
          <button type="button" class="icon-btn" title="收起（Esc）" @click="handleClose">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
              <path d="M18 6 6 18M6 6l12 12" />
            </svg>
          </button>
        </div>
      </header>

      <section class="toolbar-area">
        <div class="toolbar-card">
          <div class="toolbar-row">
            <div class="toolbar-left">
              <label
                v-if="!recallListMode"
                class="select-all"
                :class="{ checked: allDisplaySelected, indeterminate: displaySelectIndeterminate }"
                @click.stop
              >
                <input
                  type="checkbox"
                  :checked="allDisplaySelected"
                  :disabled="displayPatients.length === 0"
                  @change="handleSelectAllChange"
                />
                <span class="select-all__box" aria-hidden="true"></span>
                <span class="select-all__text">全选</span>
                <span class="select-all__cnt">{{ displayPatients.length }}</span>
              </label>
              <div class="seg-group" role="group" aria-label="患者筛选">
                <button
                  v-for="item in filterItems"
                  :key="item.key"
                  type="button"
                  class="seg-item"
                  :class="{
                    active: boardFilter === item.key,
                    'is-today': item.key === 'today',
                    'is-audit': item.key === 'pending-audit',
                    'is-execute': item.key === 'pending-execute',
                  }"
                  @click="changeBoardFilter(item.key)"
                >
                  {{ item.label }}
                  <span class="cnt">{{ item.count }}</span>
                </button>
              </div>
            </div>
            <div class="toolbar-right">
              <select v-model="boardSort" class="select" aria-label="排序">
                <option value="bed">按床号排序</option>
                <option value="day">按住院时长</option>
                <option value="name">按姓名排序</option>
              </select>
              <label class="search-wrap">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
                  <circle cx="11" cy="11" r="7" />
                  <path d="M20 20l-3.5-3.5" />
                </svg>
                <input
                  v-model="searchKeyword"
                  type="search"
                  placeholder="搜索床号、姓名、诊断或医护"
                  autocomplete="off"
                />
              </label>
            </div>
          </div>
          <div
            v-if="houseFloorGroups.length > 0"
            class="house-panel"
            role="group"
            aria-label="病房筛选"
          >
            <div class="house-panel__head">
              <span class="house-panel__title">病房</span>
              <span class="house-panel__meta">{{ houseOptions.length }} 间</span>
              <button
                v-if="selectedHouseKeys.length > 0"
                type="button"
                class="house-panel__clear"
                @click="clearHouseFilter"
              >
                清除筛选
              </button>
            </div>
            <div class="house-panel__body">
              <div
                v-for="group in houseFloorGroups"
                :key="group.floorKey"
                class="house-floor"
              >
                <span class="house-floor__label">{{ group.floorLabel }}</span>
                <div class="house-floor__chips">
                  <label
                    v-for="item in group.items"
                    :key="item.key"
                    class="house-check"
                    :class="{ checked: selectedHouseKeys.includes(item.key) }"
                    :title="item.label"
                  >
                    <input v-model="selectedHouseKeys" type="checkbox" :value="item.key" />
                    <span class="house-check__text">{{ item.shortLabel }}</span>
                    <span class="house-check__cnt">{{ item.count }}</span>
                  </label>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      <main class="content">
        <div v-if="displayPatients.length === 0" class="empty">{{ emptyText }}</div>
        <div v-else class="grid">
          <article
            v-for="row in displayPatients"
            :key="row.id"
            class="card"
            :class="{
              'is-selected': row.selected,
              'is-recall': recallListMode,
            }"
            :data-status="resolveCardStatus(row)"
            role="button"
            :tabindex="recallListMode ? -1 : 0"
            :aria-label="`${row.name || '患者'} 进入业务页，右键打开快捷操作`"
            @click="handleCardClick(row)"
            @contextmenu="handleCardContextmenu(row, $event)"
            @keydown.enter.prevent="handleCardClick(row)"
          >
            <div class="card-head">
              <div class="card-head-left">
                <label
                  v-if="!recallListMode"
                  class="card-check"
                  :class="{ checked: row.selected }"
                  @click.stop
                >
                  <input
                    type="checkbox"
                    :checked="row.selected"
                    @change="handleCardCheckChange(row, $event)"
                  />
                  <span class="card-check__box" aria-hidden="true"></span>
                </label>
                <span class="bed-badge">
                  <i class="status-dot" :class="resolveCardStatus(row)"></i>
                  {{ formatBedLabel(row) }}
                </span>
              </div>
              <div class="card-tags">
                <span
                  class="tag tag-status"
                  :class="`is-${resolveEncounterStatusTone(row)}`"
                  :title="`在院状态：${formatEncounterStatusLabel(row)}`"
                >
                  {{ formatEncounterStatusLabel(row) }}
                </span>
                <span
                  class="tag tag-fee"
                  :style="feeNatureTagStyle(row)"
                  :title="formatFeeNature(row)"
                >
                  {{ formatFeeNature(row) }}
                </span>
                <span
                  v-if="formatInsutypeChip(row)"
                  class="tag tag-insutype"
                  :title="formatInsutypeTitle(row) || undefined"
                >
                  {{ formatInsutypeChip(row) }}
                </span>
                <span v-if="isPatientAdmittedToday(row)" class="tag tag-today">今日入院</span>
                <span v-if="isNurseStationBedUnassigned(row.bedNo)" class="tag tag-postop">未分床</span>
                <span v-if="row.lowBalanceWarning || isBalanceNegative(row)" class="tag tag-warning">
                  余额预警
                </span>
                <span v-if="row.pendingAudit > 0" class="tag tag-audit">
                  校对 {{ row.pendingAudit }}
                </span>
                <span v-if="row.pendingExecute > 0" class="tag tag-execute">
                  执行 {{ row.pendingExecute }}
                </span>
              </div>
            </div>
            <div class="card-person">
              <div class="avatar" :class="isFemalePatient(row) ? 'female' : 'male'">
                <svg
                  v-if="isFemalePatient(row)"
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
                <svg
                  v-else
                  viewBox="0 0 64 64"
                  xmlns="http://www.w3.org/2000/svg"
                  aria-hidden="true"
                >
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
              </div>
              <div class="person-t">
                <div class="person-name">
                  <span class="n">{{ row.name || '—' }}</span>
                  <span class="d">{{ formatGenderAge(row) }}</span>
                </div>
                <div class="person-diag" :title="formatDiagnosis(row)">
                  {{ formatDiagnosis(row) }}
                </div>
              </div>
            </div>
            <div class="card-meta">
              <div class="item">
                <span class="k">住院号</span>
                <span class="v">{{ formatEncounterBusNo(row) }}</span>
              </div>
              <div class="item">
                <span class="k">{{ row.primaryNurseName?.trim() ? '责任护士' : '主治医生' }}</span>
                <span class="v">{{ formatPrimaryStaff(row) }}</span>
              </div>
              <div class="item">
                <span class="k">护理级别</span>
                <span class="v is-nursing">{{ formatNursingLevel(row) }}</span>
              </div>
              <div class="item">
                <span class="k">住院时长</span>
                <span class="v">{{ formatInpatientDays(row) }}</span>
              </div>
              <div class="item">
                <span class="k">余额</span>
                <span class="v" :class="{ negative: isBalanceNegative(row) || row.lowBalanceWarning }">
                  {{ formatBalance(row) }}
                </span>
              </div>
              <div class="item">
                <span class="k">预交金</span>
                <span class="v">{{ formatPrepayAmount(row) }}</span>
              </div>
            </div>
          </article>
        </div>
      </main>

      <Teleport to="body">
        <ul
          v-if="contextMenuVisible && contextMenuPatient"
          class="nurse-ls-context-menu"
          :style="{ left: `${contextMenuX}px`, top: `${contextMenuY}px` }"
          @mousedown.stop
        >
          <li
            v-for="item in SHORTCUTS"
            :key="item.key"
            class="nurse-ls-context-menu__item"
            :class="{
              'nurse-ls-context-menu__item--emphasis': item.key === 'audit',
              'is-disabled': isShortcutDisabled(contextMenuPatient, item),
            }"
            :title="resolveShortcutTitle(contextMenuPatient, item)"
            @click="runContextShortcut(item)"
          >
            {{ item.label }}
          </li>
        </ul>
      </Teleport>
    </div>
  </Transition>
</template>

<style scoped>
.nurse-ls {
  --bg: var(--el-bg-color-page, #f7f8fa);
  --surface: var(--el-bg-color, #ffffff);
  --surface-2: var(--el-fill-color-light, #f7f8fa);
  --line: var(--el-border-color-lighter, #eef0f4);
  --line-2: #b0b5bf;
  --text: var(--el-text-color-primary);
  --text-2: var(--el-text-color-regular);
  --text-3: var(--el-text-color-secondary);
  --accent: var(--el-color-primary);
  --accent-dark: var(--el-color-primary-dark-2);
  --accent-soft: var(--el-color-primary-light-9);
  --danger: var(--el-color-danger);
  --danger-soft: var(--el-color-danger-light-9);
  --warn: var(--el-color-warning);
  --warn-soft: var(--el-color-warning-light-9);
  --ok: var(--el-color-success);
  --ok-soft: var(--el-color-success-light-9);
  --r: 16px;
  --sh: 0 1px 2px rgb(16 24 40 / 4%), 0 1px 3px rgb(16 24 40 / 3%);
  --sh-h: 0 12px 28px rgb(16 24 40 / 8%), 0 2px 6px rgb(16 24 40 / 4%);
  background: var(--bg);
  bottom: 0;
  color: var(--text);
  display: flex;
  flex-direction: column;
  font-size: 14px;
  left: 0;
  line-height: 1.5;
  overflow: hidden;
  position: absolute;
  right: 0;
  top: 0;
  z-index: 40;
}

.nurse-ls :deep(svg) {
  display: block;
}

.topbar {
  align-items: center;
  background: var(--surface);
  border-bottom: 1px solid var(--line);
  display: flex;
  flex: none;
  gap: 16px;
  height: 48px;
  justify-content: space-between;
  padding: 0 20px;
  z-index: 30;
}

.brand {
  align-items: center;
  display: flex;
  gap: 12px;
  min-width: 0;
}

.logo {
  align-items: center;
  background: var(--el-color-primary);
  border-radius: 8px;
  color: var(--el-color-white, #fff);
  display: grid;
  flex: none;
  font-size: 14px;
  font-weight: 700;
  height: 30px;
  justify-content: center;
  letter-spacing: 0.5px;
  width: 30px;
}

.brand-t h1 {
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 0.1px;
  line-height: 1.2;
  margin: 0;
  white-space: nowrap;
}

.brand-t p {
  color: var(--text-3);
  font-size: 11.5px;
  margin: 0;
}

.top-meta {
  display: flex;
  flex: 1;
  gap: 10px;
  justify-content: center;
}

.meta-pill {
  align-items: center;
  background: var(--surface-2);
  border: 1px solid var(--line);
  border-radius: 18px;
  color: var(--text-2);
  display: inline-flex;
  font-size: 13px;
  gap: 8px;
  padding: 5px 14px;
  white-space: nowrap;
}

.meta-pill .dot {
  background: var(--ok);
  border-radius: 50%;
  height: 8px;
  width: 8px;
}

.meta-pill b {
  color: var(--text);
  font-size: 20px;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  line-height: 1;
}

.meta-pill--audit b {
  color: #b45309;
}

.meta-pill--execute b {
  color: #0284c7;
}

.top-actions {
  align-items: center;
  display: flex;
  gap: 14px;
}

.clock {
  border-left: 1px solid var(--line);
  padding-left: 14px;
  text-align: right;
}

.clock .t {
  font-size: 17px;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  letter-spacing: 0.3px;
  line-height: 1.2;
}

.clock .d {
  color: var(--text-3);
  font-size: 11.5px;
  white-space: nowrap;
}

.icon-btn {
  align-items: center;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 9px;
  color: var(--text-2);
  cursor: pointer;
  display: grid;
  height: 35px;
  justify-content: center;
  transition: 0.18s;
  width: 35px;
}

.icon-btn:hover {
  background: var(--surface-2);
  border-color: var(--line-2);
  color: var(--text);
}

.toolbar-area {
  flex: none;
  padding: 8px 20px 0;
}

.toolbar-card {
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 12px;
  box-shadow: var(--sh);
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  padding: 8px 10px;
}

.toolbar-row {
  align-items: center;
  display: flex;
  flex-wrap: nowrap;
  gap: 10px;
  justify-content: space-between;
  min-width: 0;
}

.seg-group {
  background: #f1f3f8;
  border-radius: 10px;
  display: inline-flex;
  gap: 2px;
  padding: 3px;
}

.seg-item {
  align-items: center;
  background: none;
  border: none;
  border-radius: 7px;
  color: var(--text-2);
  cursor: pointer;
  display: inline-flex;
  font-size: 13px;
  gap: 7px;
  padding: 6px 13px;
  transition: 0.16s;
  white-space: nowrap;
}

.seg-item:hover {
  color: var(--text);
}

.seg-item.active {
  background: var(--surface);
  box-shadow:
    0 1px 2px rgb(16 24 40 / 8%),
    0 0 0 1px rgb(16 24 40 / 4%);
  color: var(--text);
  font-weight: 600;
}

.toolbar-left {
  align-items: center;
  display: flex;
  flex: none;
  flex-wrap: nowrap;
  gap: 10px;
  min-width: 0;
}

.toolbar-right {
  align-items: center;
  border-left: 1px solid var(--line);
  display: flex;
  flex: none;
  flex-wrap: nowrap;
  gap: 10px;
  margin-left: auto;
  padding-left: 12px;
}

.select-all {
  align-items: center;
  background: #f8fafc;
  border: 1px solid #d7e3f4;
  border-radius: 8px;
  color: var(--text);
  cursor: pointer;
  display: inline-flex;
  font-size: 13px;
  gap: 6px;
  padding: 5px 10px 5px 8px;
  user-select: none;
}

.select-all:hover {
  background: #f1f6fc;
  border-color: #c5d6eb;
}

.select-all.checked,
.select-all.indeterminate {
  background: #eef4fb;
  border-color: #9eb6d4;
}

.select-all input {
  opacity: 0;
  pointer-events: none;
  position: absolute;
}

.select-all__box {
  background: #fff;
  border: 1.5px solid #7a9cc4;
  border-radius: 4px;
  flex: none;
  height: 14px;
  position: relative;
  width: 14px;
}

.select-all.checked .select-all__box,
.select-all.indeterminate .select-all__box {
  background: #5b7fa8;
  border-color: #5b7fa8;
}

.select-all.checked .select-all__box::after {
  border: solid #fff;
  border-width: 0 1.5px 1.5px 0;
  content: '';
  height: 7px;
  left: 4px;
  position: absolute;
  top: 1px;
  transform: rotate(45deg);
  width: 4px;
}

.select-all.indeterminate:not(.checked) .select-all__box::after {
  background: #fff;
  content: '';
  height: 2px;
  left: 3px;
  position: absolute;
  top: 5px;
  width: 8px;
}

.select-all__text {
  font-weight: 600;
}

.select-all__cnt {
  background: #e4ecf6;
  border-radius: 5px;
  color: #5b7fa8;
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  line-height: 1;
  padding: 2px 5px;
}

.seg-item.is-today.active {
  color: var(--ok);
}

.seg-item.is-today.active .cnt {
  background: var(--ok);
  color: #fff;
}

.seg-item.is-audit.active {
  color: #c2410c;
}

.seg-item.is-audit.active .cnt {
  background: #c2410c;
  color: #fff;
}

.seg-item.is-execute.active {
  color: #0369a1;
}

.seg-item.is-execute.active .cnt {
  background: #0369a1;
  color: #fff;
}

.seg-item .cnt {
  align-items: center;
  background: rgb(16 24 40 / 7%);
  border-radius: 5px;
  color: var(--text-2);
  display: inline-grid;
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  height: 17px;
  justify-content: center;
  min-width: 18px;
  padding: 0 5px;
}

.seg-item.active .cnt {
  background: var(--text);
  color: #fff;
}

.house-panel {
  border-top: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
  padding-top: 8px;
}

.house-panel__head {
  align-items: center;
  display: flex;
  gap: 8px;
  min-width: 0;
}

.house-panel__title {
  color: var(--text);
  flex: none;
  font-size: 12.5px;
  font-weight: 700;
}

.house-panel__meta {
  color: var(--text-3);
  flex: 1;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.house-panel__clear {
  background: none;
  border: none;
  color: var(--accent);
  cursor: pointer;
  flex: none;
  font-size: 12px;
  font-weight: 600;
  padding: 0;
}

.house-panel__clear:hover {
  color: var(--accent-dark);
  text-decoration: underline;
}

.house-panel__body {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.house-floor {
  align-items: center;
  display: flex;
  gap: 8px;
  min-width: 0;
}

.house-floor__label {
  align-items: center;
  background: #eef2f7;
  border-radius: 7px;
  color: #475569;
  display: inline-flex;
  flex: none;
  font-size: 12.5px;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  height: 30px;
  justify-content: center;
  letter-spacing: 0.02em;
  min-width: 36px;
  padding: 0 8px;
}

.house-floor__chips {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  gap: 6px;
  min-width: 0;
}

.house-check {
  align-items: center;
  background: var(--el-fill-color-blank, #fff);
  border: 1.5px solid var(--line-2);
  border-radius: 8px;
  color: var(--text);
  cursor: pointer;
  display: inline-flex;
  flex: none;
  font-size: 14px;
  gap: 8px;
  justify-content: center;
  min-width: 72px;
  padding: 6px 14px;
  transition: 0.16s;
  user-select: none;
  white-space: nowrap;
}

.house-check:hover {
  background: var(--accent-soft);
  border-color: var(--el-color-primary-light-5);
}

.house-check.checked {
  background: var(--accent-soft);
  border-color: var(--accent);
  box-shadow: inset 0 0 0 1px var(--accent);
  color: var(--accent-dark);
}

.house-check input {
  opacity: 0;
  pointer-events: none;
  position: absolute;
}

.house-check__text {
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  line-height: 1.2;
  min-width: 2em;
  text-align: center;
}

.house-check__cnt {
  background: var(--el-color-primary-light-8);
  border-radius: 5px;
  color: var(--accent);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  line-height: 1;
  min-width: 1.25em;
  padding: 3px 6px;
  text-align: center;
}

.house-check.checked .house-check__cnt {
  background: var(--accent);
  color: var(--el-color-white, #fff);
}

.select {
  appearance: none;
  background: var(--surface)
    url("data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='11' height='11' viewBox='0 0 24 24' fill='none' stroke='%2398a2b3' stroke-width='2.5' stroke-linecap='round'><path d='M6 9l6 6 6-6'/></svg>")
    no-repeat right 11px center;
  border: 1px solid var(--line);
  border-radius: 8px;
  color: var(--text-2);
  cursor: pointer;
  font-size: 13px;
  height: 34px;
  outline: none;
  padding: 0 30px 0 12px;
}

.select:hover {
  background-color: var(--surface-2);
  border-color: var(--line-2);
}

.select:focus {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--el-color-primary-light-8);
}

.search-wrap {
  position: relative;
  width: 250px;
}

.search-wrap svg {
  color: var(--text-3);
  height: 15px;
  left: 12px;
  pointer-events: none;
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  width: 15px;
}

.search-wrap input {
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 8px;
  font-size: 13.5px;
  height: 34px;
  outline: none;
  padding: 0 13px 0 35px;
  transition: 0.18s;
  width: 100%;
}

.search-wrap input::placeholder {
  color: var(--text-3);
}

.search-wrap input:hover {
  border-color: var(--line-2);
}

.search-wrap input:focus {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--el-color-primary-light-8);
}

.search-wrap input::-webkit-search-cancel-button {
  appearance: none;
}

.content {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 10px 20px 28px;
}

.grid {
  display: grid;
  gap: 18px;
  grid-template-columns: repeat(auto-fill, minmax(316px, 1fr));
}

.card {
  background: var(--surface);
  border: 1px solid var(--line-2);
  border-radius: var(--r);
  box-shadow:
    0 1px 2px rgb(16 24 40 / 5%),
    0 4px 12px rgb(16 24 40 / 6%);
  cursor: pointer;
  outline: none;
  padding: 16px;
  position: relative;
  transition:
    border-color 0.2s,
    box-shadow 0.25s,
    transform 0.2s;
}

.card:hover:not(.is-recall),
.card:focus-visible:not(.is-recall) {
  border-color: var(--el-color-primary-light-5);
  box-shadow: var(--sh-h);
  transform: translateY(-2px);
}

.card.is-selected {
  border-color: var(--accent);
  box-shadow: 0 0 0 1px var(--accent), var(--sh-h);
}

.card.is-recall {
  cursor: default;
}

.card-head {
  align-items: center;
  display: flex;
  gap: 10px;
  justify-content: space-between;
  margin-bottom: 14px;
}

.card-head-left {
  align-items: center;
  display: inline-flex;
  gap: 8px;
  min-width: 0;
}

.card-check {
  align-items: center;
  cursor: pointer;
  display: inline-flex;
  flex: none;
  user-select: none;
}

.card-check input {
  opacity: 0;
  pointer-events: none;
  position: absolute;
}

.card-check__box {
  background: var(--surface);
  border: 1.5px solid var(--el-color-primary-light-3);
  border-radius: 4px;
  height: 15px;
  position: relative;
  width: 15px;
}

.card-check.checked .card-check__box {
  background: var(--accent);
  border-color: var(--accent);
}

.card-check.checked .card-check__box::after {
  border: solid var(--el-color-white, #fff);
  border-width: 0 1.5px 1.5px 0;
  content: '';
  height: 8px;
  left: 4px;
  position: absolute;
  top: 1px;
  transform: rotate(45deg);
  width: 4px;
}

.bed-badge {
  align-items: center;
  color: var(--text);
  display: inline-flex;
  font-size: 15px;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  gap: 7px;
  letter-spacing: -0.1px;
}

.status-dot {
  border-radius: 50%;
  flex: none;
  height: 7px;
  width: 7px;
}

.status-dot.new {
  background: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-soft);
}

.status-dot.postop {
  background: var(--warn);
  box-shadow: 0 0 0 3px var(--warn-soft);
}

.status-dot.normal {
  background: #d4d4d8;
  box-shadow: 0 0 0 3px #f4f4f5;
}

.card-tags {
  align-items: center;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  justify-content: flex-end;
}

.tag {
  border-radius: 6px;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.1px;
  line-height: 1.6;
  padding: 2px 9px;
  white-space: nowrap;
}

.tag-warning {
  background: #fee2e2;
  color: #dc2626;
}

.tag-today {
  background: var(--ok-soft);
  color: #047857;
}

.tag-postop {
  background: var(--warn-soft);
  color: #b45309;
}

.tag-insutype {
  background: #f1f5f9;
  color: #334155;
}

.tag-audit {
  background: #fff7ed;
  color: #c2410c;
}

.tag-execute {
  background: #e0f2fe;
  color: #0369a1;
}

.tag-status.is-registered {
  background: #eef2ff;
  color: #4338ca;
}

.tag-status.is-in-progress {
  background: #ecfdf5;
  color: #047857;
}

.tag-status.is-on-hold,
.tag-status.is-pending {
  background: #fff7ed;
  color: #c2410c;
}

.tag-status.is-completed {
  background: #eff6ff;
  color: #1d4ed8;
}

.tag-status.is-discharged,
.tag-status.is-default {
  background: #f1f5f9;
  color: #64748b;
}

.card-person {
  align-items: center;
  display: flex;
  gap: 13px;
  margin-bottom: 13px;
}

.avatar {
  background: transparent;
  border-radius: 50%;
  box-shadow: 0 1px 3px rgb(16 24 40 / 10%);
  display: grid;
  flex: none;
  height: 46px;
  overflow: hidden;
  place-items: center;
  position: relative;
  width: 46px;
}

.avatar svg {
  display: block;
  height: 100%;
  width: 100%;
}

.person-t {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.person-name {
  align-items: baseline;
  display: flex;
  gap: 8px;
}

.person-name .n {
  color: var(--text);
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.2px;
  line-height: 1.1;
}

.person-name .d {
  color: var(--text-2);
  font-size: 12.5px;
  font-weight: 400;
}

.person-diag {
  color: var(--text-2);
  font-size: 13px;
  font-weight: 400;
  line-height: 1.45;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-meta {
  background: var(--surface-2);
  border: 1px solid var(--line);
  border-radius: 10px;
  display: grid;
  gap: 11px 0;
  grid-template-columns: 1fr 1fr 1fr;
  margin-bottom: 0;
  padding: 11px 4px;
}

.card-meta .item {
  border-left: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  padding: 0 12px;
}

.card-meta .item:nth-child(3n + 1) {
  border-left: none;
  padding-left: 14px;
}

.card-meta .item:nth-child(3n) {
  padding-right: 14px;
}

.card-meta .k {
  color: var(--text-3);
  font-size: 10.5px;
  font-weight: 500;
  letter-spacing: 0.2px;
  white-space: nowrap;
}

.card-meta .v {
  color: var(--text);
  font-size: 13px;
  font-weight: 600;
  letter-spacing: -0.1px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-meta .v.negative {
  color: var(--danger);
}

.card-meta .v.is-nursing {
  color: var(--accent);
}

.empty {
  color: var(--text-3);
  font-size: 13.5px;
  padding: 100px 0;
  text-align: center;
}

.nurse-ls-fade-enter-active,
.nurse-ls-fade-leave-active {
  transition: opacity 0.2s ease;
}

.nurse-ls-fade-enter-from,
.nurse-ls-fade-leave-to {
  opacity: 0;
}

@media (max-width: 1180px) {
  .top-meta {
    display: none;
  }
}

@media (max-width: 1000px) {
  .toolbar-row {
    align-items: stretch;
    flex-wrap: wrap;
    gap: 8px;
  }

  .toolbar-right {
    border-left: none;
    border-top: 1px solid var(--line);
    margin-left: 0;
    padding-left: 0;
    padding-top: 8px;
    width: 100%;
  }

  .search-wrap {
    flex: 1;
    width: auto;
  }
}

@media (max-width: 900px) {
  .clock {
    display: none;
  }

  .seg-group {
    overflow-x: auto;
  }

  .grid {
    grid-template-columns: 1fr;
  }

  .content {
    padding: 8px 14px 24px;
  }

  .toolbar-area {
    padding: 6px 14px 0;
  }

  .topbar {
    height: 44px;
    padding: 0 14px;
  }

  .brand-t h1 {
    font-size: 14px;
  }
}
</style>

<style>
/* Teleport 到 body，不可 scoped */
.nurse-ls-context-menu {
  position: fixed;
  z-index: 4000;
  min-width: 148px;
  margin: 0;
  padding: 4px 0;
  list-style: none;
  background: var(--el-bg-color-overlay);
  border: 1px solid #b0b5bf;
  border-radius: 4px;
  box-shadow: var(--el-box-shadow-light);
  user-select: none;
}

.nurse-ls-context-menu__item {
  padding: 8px 16px;
  color: var(--el-text-color-primary);
  font-size: 14px;
  line-height: 1.4;
  white-space: nowrap;
  cursor: pointer;
}

.nurse-ls-context-menu__item:hover:not(.is-disabled) {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}

.nurse-ls-context-menu__item--emphasis {
  color: var(--el-color-primary);
  font-weight: 600;
}

.nurse-ls-context-menu__item.is-disabled {
  color: var(--el-text-color-disabled);
  cursor: not-allowed;
}
</style>
