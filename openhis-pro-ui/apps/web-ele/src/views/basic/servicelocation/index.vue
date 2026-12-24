<script lang="ts" setup>
/**
 * 取药科室配置（L2）：左侧开立科室树 + 右侧 L2ListShell 行编辑表。
 */
import type { ServiceLocationItem } from '#/api/basic/service-location';
import type { ApiOptionItem } from '#/types/api-response';

import { computed, nextTick, onActivated, onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import { CopyDocument, Delete, DocumentCopy, Plus } from '@element-plus/icons-vue';

import {
  ElButton,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
  ElTree,
} from 'element-plus';

import {
  initServiceLocationApi,
  isMedicationItemTable,
  isDeviceItemTable,
  listServiceLocationByOrganizationApi,
  normalizeServiceLocationOptionItems,
  resolveCategoryOptionsForItemTable,
  resolveMethodOptionsForRule,
  saveServiceLocationConfigApi,
} from '#/api/basic/service-location';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';

import AddItemRuleDialog, { type AddItemRuleConfirmPayload } from './add-item-rule-dialog.vue';
import {
  USE_SERVICE_LOCATION_MOCK,
  getMockInitData,
  getMockRulesByOrganization,
  saveMockRulesByOrganization,
  type MockOrgTreeNode,
} from './service-location-mock';

defineOptions({ name: 'BasicServiceLocation' });

/** 规则行本地草稿主键（未落库行） */
interface DraftRow extends ServiceLocationItem {
  _clientKey: string;
}

/** 跨科室复制时暂存的规则模板（不含科室与主键） */
interface CopiedRuleTemplate {
  itemTable?: string;
  distributionCategoryCode?: string;
  itemDefinitionId?: string;
  itemDefinitionName?: string;
  typeCode?: string;
  methodCode?: string;
  defLocationId?: string;
  startTime?: string;
  endTime?: string;
}

const orgTree = ref<MockOrgTreeNode[]>([]);
const currentOrgId = ref('');
const currentOrgName = ref('');
const treeLoading = ref(false);

const savedSnapshot = ref('');
const draftRows = ref<DraftRow[]>([]);
const loading = ref(false);
const addItemDialogVisible = ref(false);

const elTableRef = ref<InstanceType<typeof ElTable> | null>(null);
const selectedRows = ref<DraftRow[]>([]);
const copiedRuleTemplates = ref<CopiedRuleTemplate[]>([]);
const copiedFromOrgName = ref('');

const itemTableOptions = ref<ApiOptionItem[]>([]);
const medicationCategoryOptions = ref<ApiOptionItem[]>([]);
const deviceCategoryOptions = ref<ApiOptionItem[]>([]);
const defLocationOptions = ref<ApiOptionItem[]>([]);
const westernMethodOptions = ref<ApiOptionItem[]>([]);
const tcmMethodOptions = ref<ApiOptionItem[]>([]);
const deviceTypeCodeOptions = ref<ApiOptionItem[]>([]);

const queryParams = ref({ pageNo: 1, pageSize: 20 });

/** 生效时段默认：全天 */
const DEFAULT_START_TIME = '00:00:00';
const DEFAULT_END_TIME = '23:59:59';

let clientKeySeed = 0;

const isDirty = computed(() => serializeRows(draftRows.value) !== savedSnapshot.value);

const hasCopiedRules = computed(() => copiedRuleTemplates.value.length > 0);

/**
 * 行级 UI 元数据：优先级与上移/下移一次算完。
 * 禁止在模板里对每行再扫全表（否则 N 行编辑控件重渲时变成 O(N²) 卡死）。
 */
const rowUiMetaByKey = computed(() => {
  const rows = draftRows.value;
  const groupSeq = new Map<string, number>();
  const meta = new Map<
    string,
    { groupPriority: number | undefined; canMoveUp: boolean; canMoveDown: boolean }
  >();
  for (let index = 0; index < rows.length; index++) {
    const row = rows[index];
    if (!row) {
      continue;
    }
    let groupPriority: number | undefined;
    if (row.itemTable && row.distributionCategoryCode) {
      const groupKey = buildPriorityGroupKey(row);
      const next = (groupSeq.get(groupKey) ?? 0) + 1;
      groupSeq.set(groupKey, next);
      groupPriority = next;
    }
    const canMoveUp = Boolean(findAdjacentRowInSameGroupAt(rows, index, -1));
    const canMoveDown = Boolean(findAdjacentRowInSameGroupAt(rows, index, 1));
    meta.set(row._clientKey, { groupPriority, canMoveUp, canMoveDown });
  }
  return meta;
});

/** 当前页草稿行（客户端分页） */
const pagedDraftRows = computed(() => {
  const pageNo = queryParams.value.pageNo;
  const pageSize = queryParams.value.pageSize || 20;
  const start = (pageNo - 1) * pageSize;
  return draftRows.value.slice(start, start + pageSize);
});

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (queryParams.value.pageNo - 1) * (queryParams.value.pageSize || 20) + index + 1;
}

/** 底栏分页（客户端切片，不重新请求） */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
}

/** 生成行草稿唯一键 */
function nextClientKey() {
  return `draft:${++clientKeySeed}`;
}

/** 解析生效时段，双空时回落为全天默认 */
function resolveEffectiveTimeRange(startTime?: string, endTime?: string) {
  if (!startTime && !endTime) {
    return { startTime: DEFAULT_START_TIME, endTime: DEFAULT_END_TIME };
  }
  return {
    startTime: startTime ?? DEFAULT_START_TIME,
    endTime: endTime ?? DEFAULT_END_TIME,
  };
}

/** 判断是否为指定物品规则行 */
function isItemSpecificRule(row: ServiceLocationItem) {
  return Boolean(row.itemDefinitionId);
}

/** 取规则行展示用标签（类别 / 指定物品） */
function rowRuleLabel(row: ServiceLocationItem) {
  return isItemSpecificRule(row) ? '指定物品规则' : '类别规则';
}

/** 将规则行序列化用于脏检查 */
function serializeRows(rows: ServiceLocationItem[]) {
  return JSON.stringify(
    rows.map((row) => ({
      itemTable: row.itemTable ?? '',
      distributionCategoryCode: row.distributionCategoryCode ?? '',
      itemDefinitionId: row.itemDefinitionId ?? '',
      typeCode: row.typeCode ?? '',
      methodCode: row.methodCode ?? '',
      defLocationId: row.defLocationId ?? '',
      startTime: row.startTime ?? '',
      endTime: row.endTime ?? '',
      priority: row.priority ?? 0,
      displayOrder: row.displayOrder ?? 0,
    })),
  );
}

/**
 * 规则配置唯一键（BR-SLT-004）：匹配条件 + 取药药房。
 * 同条件可指向多个药房（靠 priority 排候选序）；仅「条件+药房」全同才算重复。
 */
function buildRuleConfigKey(row: ServiceLocationItem) {
  return [
    row.itemTable ?? '',
    row.distributionCategoryCode ?? '',
    row.itemDefinitionId ?? '',
    row.typeCode ?? '',
    row.methodCode ?? '',
    row.startTime ?? '',
    row.endTime ?? '',
    row.defLocationId ?? '',
  ].join('|');
}

/** 优先级竞争组：同匹配条件（不含药房）才互相比优先级；含种类/用法/时段 */
function buildPriorityGroupKey(row: ServiceLocationItem) {
  return [
    row.itemTable ?? '',
    row.distributionCategoryCode ?? '',
    row.itemDefinitionId ?? '',
    row.typeCode ?? '',
    row.methodCode ?? '',
    row.startTime ?? '',
    row.endTime ?? '',
  ].join('|');
}

/** 从预计算元数据取组内展示优先级 */
function resolveGroupPriority(row: DraftRow) {
  return rowUiMetaByKey.value.get(row._clientKey)?.groupPriority;
}

/**
 * 在给定行数组上查找同竞争组相邻行（供预计算与上移/下移复用）。
 *
 * @param rows 当前科室草稿全表
 * @param index 锚点行下标
 * @param direction -1 向上 / 1 向下
 * @returns 同匹配条件下相邻可交换行；无则 undefined
 */
function findAdjacentRowInSameGroupAt(
  rows: DraftRow[],
  index: number,
  direction: -1 | 1,
): DraftRow | undefined {
  const row = rows[index];
  if (!row) {
    return undefined;
  }
  const groupKey = buildPriorityGroupKey(row);
  let cursor = index + direction;
  while (cursor >= 0 && cursor < rows.length) {
    const candidate = rows[cursor];
    if (candidate && buildPriorityGroupKey(candidate) === groupKey) {
      return candidate;
    }
    cursor += direction;
  }
  return undefined;
}

/** 查找同竞争组内相邻可交换行 */
function findAdjacentRowInSameGroup(row: DraftRow, direction: -1 | 1) {
  const rows = draftRows.value;
  const index = rows.findIndex((item) => item._clientKey === row._clientKey);
  if (index < 0) {
    return undefined;
  }
  return findAdjacentRowInSameGroupAt(rows, index, direction);
}

/** 校验 HH:mm:ss */
function parseTimeToSeconds(time: string | undefined): number | undefined {
  if (!time) {
    return undefined;
  }
  const match = /^(\d{2}):(\d{2}):(\d{2})$/.exec(time.trim());
  if (!match) {
    return undefined;
  }
  const hour = Number(match[1]);
  const minute = Number(match[2]);
  const second = Number(match[3]);
  if (hour > 23 || minute > 59 || second > 59) {
    return undefined;
  }
  return hour * 3600 + minute * 60 + second;
}

/** 按物品表取对应发放类别下拉 */
function categoryOptionsForItemTable(itemTable: string | undefined) {
  return resolveCategoryOptionsForItemTable(
    itemTable,
    medicationCategoryOptions.value,
    deviceCategoryOptions.value,
  );
}

/** 按物品表与发放类别取对应用法下拉 */
function methodOptionsForRow(row: ServiceLocationItem) {
  return resolveMethodOptionsForRule(
    row.itemTable,
    row.distributionCategoryCode,
    westernMethodOptions.value,
    tcmMethodOptions.value,
  );
}

/** 发放类别变更时清空已选用法（码表切换） */
function handleDistributionCategoryChange(row: DraftRow) {
  row.methodCode = undefined;
}

/** 物品类型变更时清空已选发放类别、种类与用法 */
function handleItemTableChange(row: DraftRow) {
  row.distributionCategoryCode = undefined;
  row.typeCode = undefined;
  row.methodCode = undefined;
}

/** 选项 value 转展示文案 */
function optionLabel(options: ApiOptionItem[], value: string | undefined) {
  if (!value) {
    return '-';
  }
  return options.find((item) => String(item.value) === String(value))?.label ?? value;
}

/**
 * 种类列只读文案（单品行 / 非耗材行：不挂 ElSelect）。
 *
 * @param row 规则草稿行
 */
function typeCodeReadonlyText(row: DraftRow) {
  // 非耗材行无种类维
  if (!isDeviceItemTable(row.itemTable)) {
    return '仅耗材';
  }
  // 空码表示通配种类
  if (!row.typeCode) {
    return '不限种类';
  }
  return optionLabel(deviceTypeCodeOptions.value, row.typeCode);
}

/**
 * 用法列只读文案（单品行 / 非药品行 / 未选发放类别：不挂 ElSelect）。
 *
 * @param row 规则草稿行
 */
function methodCodeReadonlyText(row: DraftRow) {
  // 耗材无给药途径维
  if (!isMedicationItemTable(row.itemTable)) {
    return '耗材不限';
  }
  // 未选发放类别时无法判定中西药用法码表
  if (!row.distributionCategoryCode) {
    return '请先选发放类别';
  }
  // 空码表示用法通配
  if (!row.methodCode) {
    return '不限';
  }
  return optionLabel(methodOptionsForRow(row), row.methodCode);
}

/** 将接口行转为草稿行（含类别默认与指定物品）；主键字段统一 string，避免 ElSelect 对不上 option */
function toDraftRows(rows: ServiceLocationItem[]): DraftRow[] {
  return rows.map((row) => {
    const timeRange = resolveEffectiveTimeRange(row.startTime, row.endTime);
    return {
      ...row,
      ...timeRange,
      id: row.id != null && String(row.id).trim() !== '' ? String(row.id) : undefined,
      organizationId:
        row.organizationId != null && String(row.organizationId).trim() !== ''
          ? String(row.organizationId)
          : undefined,
      itemDefinitionId:
        row.itemDefinitionId != null && String(row.itemDefinitionId).trim() !== ''
          ? String(row.itemDefinitionId)
          : undefined,
      defLocationId:
        row.defLocationId != null && String(row.defLocationId).trim() !== ''
          ? String(row.defLocationId)
          : undefined,
      _clientKey: row.id ? `persisted:${String(row.id)}` : nextClientKey(),
    };
  });
}

/**
 * 取药药房下拉：init 选项 + 当前草稿行已选库位（用列表 enrich 的名称兜底回显）。
 * 避免选项未含该库位或 value 类型不一致时 ElSelect 直接显示数字 ID。
 */
const defLocationSelectOptions = computed(() => {
  const seen = new Set<string>();
  const result: ApiOptionItem[] = [];
  for (const item of defLocationOptions.value) {
    const value = String(item.value ?? '').trim();
    if (!value || seen.has(value)) {
      continue;
    }
    seen.add(value);
    result.push({
      value,
      label: String(item.label ?? '').trim() || value,
      sort: item.sort,
    });
  }
  for (const row of draftRows.value) {
    const value = String(row.defLocationId ?? '').trim();
    if (!value || seen.has(value)) {
      continue;
    }
    seen.add(value);
    const label = String(row.defLocationName ?? '').trim();
    result.unshift({ value, label: label || value });
  }
  return result;
});

/** 按竞争组聚拢行：组顺序保留首次出现位置，组内按已存 priority 升序 */
function sortRowsByPriorityGroup(rows: DraftRow[]) {
  const groupFirstIndex = new Map<string, number>();
  const groupMap = new Map<string, DraftRow[]>();

  rows.forEach((row, index) => {
    const key = buildPriorityGroupKey(row);
    if (!groupFirstIndex.has(key)) {
      groupFirstIndex.set(key, index);
      groupMap.set(key, []);
    }
    groupMap.get(key)!.push(row);
  });

  const orderedKeys = [...groupFirstIndex.entries()]
    .sort((left, right) => left[1] - right[1])
    .map(([key]) => key);

  const result: DraftRow[] = [];
  for (const key of orderedKeys) {
    const members = [...(groupMap.get(key) ?? [])];
    members.sort((left, right) => (left.priority ?? 0) - (right.priority ?? 0));
    result.push(...members);
  }
  return result;
}

/** 将选中行转为可跨科室粘贴的模板 */
function toCopiedTemplates(rows: DraftRow[]): CopiedRuleTemplate[] {
  return rows.map((row) => ({
    itemTable: row.itemTable,
    distributionCategoryCode: row.distributionCategoryCode,
    itemDefinitionId: row.itemDefinitionId,
    itemDefinitionName: row.itemDefinitionName,
    typeCode: row.typeCode,
    methodCode: row.methodCode,
    defLocationId: row.defLocationId,
    startTime: row.startTime,
    endTime: row.endTime,
  }));
}

/** 判断当前行是否可在竞争组内上移 */
function canMoveRowUp(row: DraftRow) {
  return Boolean(rowUiMetaByKey.value.get(row._clientKey)?.canMoveUp);
}

/** 判断当前行是否可在竞争组内下移 */
function canMoveRowDown(row: DraftRow) {
  return Boolean(rowUiMetaByKey.value.get(row._clientKey)?.canMoveDown);
}

/** 初始化下拉与科室树 */
async function initPage() {
  treeLoading.value = true;
  try {
    if (USE_SERVICE_LOCATION_MOCK) {
      const initData = getMockInitData();
      orgTree.value = initData.organizationTree;
      itemTableOptions.value = normalizeServiceLocationOptionItems(initData.itemTableOptions);
      medicationCategoryOptions.value = normalizeServiceLocationOptionItems(
        initData.medicationCategoryOptions,
      );
      deviceCategoryOptions.value = normalizeServiceLocationOptionItems(
        initData.deviceCategoryOptions,
      );
      defLocationOptions.value = normalizeServiceLocationOptionItems(initData.defLocationOptions);
      westernMethodOptions.value = normalizeServiceLocationOptionItems(initData.methodCodeOptions);
      tcmMethodOptions.value = normalizeServiceLocationOptionItems(initData.tcmMethodCodeOptions);
      deviceTypeCodeOptions.value = normalizeServiceLocationOptionItems(
        initData.deviceTypeCodeOptions,
      );
      return;
    }
    const initData = await initServiceLocationApi();
    orgTree.value =
      (initData.organizationOptions || []).map((item) => ({
        id: String(item.value),
        name: item.label,
        children:
          item.children?.map((child: ApiOptionItem) => ({
            id: String(child.value),
            name: child.label,
            children:
              (child as ApiOptionItem & { children?: ApiOptionItem[] }).children?.map(
                (grand: ApiOptionItem) => ({
                  id: String(grand.value),
                  name: grand.label,
                }),
              ) ?? [],
          })) ?? [],
      })) || [];
    itemTableOptions.value = normalizeServiceLocationOptionItems(initData.itemTableOptions);
    medicationCategoryOptions.value = normalizeServiceLocationOptionItems(
      initData.medicationCategoryOptions,
    );
    deviceCategoryOptions.value = normalizeServiceLocationOptionItems(
      initData.deviceCategoryOptions,
    );
    defLocationOptions.value = normalizeServiceLocationOptionItems(initData.defLocationOptions);
    westernMethodOptions.value = normalizeServiceLocationOptionItems(initData.methodCodeOptions);
    tcmMethodOptions.value = normalizeServiceLocationOptionItems(initData.tcmMethodCodeOptions);
    deviceTypeCodeOptions.value = normalizeServiceLocationOptionItems(
      initData.deviceTypeCodeOptions,
    );
  } finally {
    treeLoading.value = false;
  }
}

/** 清空表格勾选状态 */
/** 清空表格勾选 */
async function clearSelection() {
  selectedRows.value = [];
  await nextTick();
  elTableRef.value?.clearSelection();
}

/** 加载当前科室全部规则 */
async function loadRulesForCurrentOrg() {
  if (!currentOrgId.value) {
    draftRows.value = [];
    savedSnapshot.value = serializeRows([]);
    await clearSelection();
    return;
  }
  queryParams.value.pageNo = 1;
  loading.value = true;
  try {
    let rows: ServiceLocationItem[] = [];
    if (USE_SERVICE_LOCATION_MOCK) {
      rows = getMockRulesByOrganization(currentOrgId.value);
    } else {
      rows = await listServiceLocationByOrganizationApi({
        organizationId: currentOrgId.value,
      });
    }
    draftRows.value = toDraftRows(rows);
    savedSnapshot.value = serializeRows(draftRows.value);
    await clearSelection();
  } catch {
    draftRows.value = [];
    savedSnapshot.value = serializeRows([]);
    await clearSelection();
    ElMessage.error('加载取药科室配置失败，请稍后重试');
  } finally {
    loading.value = false;
  }
}

function isOrgTreeLeafNode(data: MockOrgTreeNode, treeNode: { isLeaf?: boolean }): boolean {
  if (treeNode.isLeaf === false) {
    return false;
  }
  const children = data.children;
  return !children || children.length === 0;
}

/** 选中叶子科室 */
async function handleOrgNodeClick(data: MockOrgTreeNode, treeNode: { isLeaf?: boolean }) {
  if (!isOrgTreeLeafNode(data, treeNode)) {
    return;
  }
  if (data.id === currentOrgId.value) {
    return;
  }
  currentOrgId.value = data.id;
  currentOrgName.value = data.name;
  await loadRulesForCurrentOrg();
}

/** 表格勾选变更 */
function handleSelectionChange(selection: DraftRow[] | Record<string, unknown>[]) {
  selectedRows.value = selection.filter(
    (row): row is DraftRow => typeof (row as DraftRow)._clientKey === 'string',
  );
}

/** 校验单行 */
function validateRow(row: ServiceLocationItem): boolean {
  const label = rowRuleLabel(row);
  if (!row.itemTable) {
    ElMessage.error(`${label}：物品类型不能为空`);
    return false;
  }
  if (!row.distributionCategoryCode) {
    ElMessage.error(`${label}：发放类别不能为空`);
    return false;
  }
  if (isItemSpecificRule(row) && !row.itemDefinitionId) {
    ElMessage.error(`${label}：具体物品不能为空`);
    return false;
  }
  if (!row.defLocationId) {
    ElMessage.error(`${label}：取药药房不能为空`);
    return false;
  }
  const methodOptions = methodOptionsForRow(row);
  if (row.methodCode) {
    const methodValid = methodOptions.some((item) => String(item.value) === String(row.methodCode));
    if (!methodValid) {
      ElMessage.error(`${label}：用法编码不在当前字典范围内`);
      return false;
    }
  }
  // 开始/结束均未填表示全天；只填一侧则校验不通过
  if (row.startTime || row.endTime) {
    if (!row.startTime || !row.endTime) {
      ElMessage.error(`${label}：生效时段须填写完整，或留空表示全天`);
      return false;
    }
    const startSeconds = parseTimeToSeconds(row.startTime);
    const endSeconds = parseTimeToSeconds(row.endTime);
    if (startSeconds === undefined || endSeconds === undefined) {
      ElMessage.error(`${label}：时间格式不正确`);
      return false;
    }
    if (startSeconds >= endSeconds) {
      ElMessage.error(`${label}：开始时间须早于结束时间`);
      return false;
    }
  }
  return true;
}

/** 校验「匹配条件 + 取药药房」不重复（同条件不同药房允许） */
function validateNoDuplicateRules(rows: ServiceLocationItem[]): boolean {
  const seen = new Set<string>();
  for (const row of rows) {
    const key = buildRuleConfigKey(row);
    if (seen.has(key)) {
      ElMessage.error('存在完全相同的规则（条件与取药药房均重复），请检查');
      return false;
    }
    seen.add(key);
  }
  return true;
}

/** 按竞争组写入 priority（组内 1..N）；displayOrder 仅配置页展示序，用整表行序 */
function normalizePriorities(rows: DraftRow[]) {
  const groupSeq = new Map<string, number>();
  rows.forEach((row, index) => {
    const key = buildPriorityGroupKey(row);
    const next = (groupSeq.get(key) ?? 0) + 1;
    groupSeq.set(key, next);
    // 同匹配条件多药房：1=首选，2=次选（无库存再落下一房）；不同条件各自从 1 起
    row.priority = next;
    row.displayOrder = index + 1;
  });
}

/** 在竞争组内与相邻行交换位置，并同步组内 priority */
function handleMoveRow(row: DraftRow, direction: -1 | 1) {
  const rows = [...draftRows.value];
  const index = rows.findIndex((item) => item._clientKey === row._clientKey);
  if (index < 0) {
    return;
  }
  const neighbor = findAdjacentRowInSameGroup(row, direction);
  if (!neighbor) {
    return;
  }
  const neighborIndex = rows.findIndex((item) => item._clientKey === neighbor._clientKey);
  if (neighborIndex < 0) {
    return;
  }
  const current = rows[index];
  const adjacent = rows[neighborIndex];
  if (!current || !adjacent) {
    return;
  }
  rows[index] = adjacent;
  rows[neighborIndex] = current;
  draftRows.value = rows;
  normalizePriorities(draftRows.value);
}

/** 新增类别默认规则 */
function handleAddCategoryRule() {
  if (!currentOrgId.value) {
    ElMessage.warning('请先在左侧选择开立科室');
    return;
  }
  draftRows.value.push({
    _clientKey: nextClientKey(),
    organizationId: currentOrgId.value,
    itemTable: undefined,
    distributionCategoryCode: undefined,
    defLocationId: undefined,
    startTime: DEFAULT_START_TIME,
    endTime: DEFAULT_END_TIME,
  });
  normalizePriorities(draftRows.value);
}

/** 打开指定物品弹窗 */
function handleOpenAddItemDialog() {
  if (!currentOrgId.value) {
    ElMessage.warning('请先在左侧选择开立科室');
    return;
  }
  addItemDialogVisible.value = true;
}

/** 弹窗确认后追加指定物品规则行到主表 */
function handleAddItemRuleConfirm(payload: AddItemRuleConfirmPayload) {
  let addedCount = 0;
  // 每个选中物品各生成一条草稿行；同物品可再配不同药房，故不按条件键跳过
  for (const item of payload.items) {
    const draft: DraftRow = {
      _clientKey: nextClientKey(),
      organizationId: currentOrgId.value,
      itemTable: payload.itemTable,
      distributionCategoryCode: payload.distributionCategoryCode,
      itemDefinitionId: String(item.value),
      itemDefinitionName: item.label,
      defLocationId: undefined,
      startTime: DEFAULT_START_TIME,
      endTime: DEFAULT_END_TIME,
    };
    draftRows.value.push(draft);
    addedCount += 1;
  }
  if (!addedCount) {
    ElMessage.warning('未选中任何物品');
    return;
  }
  normalizePriorities(draftRows.value);
  ElMessage.success(`已新增 ${addedCount} 条指定物品规则，请配置取药药房后保存`);
}

/** 复制选中规则到剪贴板，供其他科室粘贴 */
function handleCopySelected() {
  if (!currentOrgId.value) {
    ElMessage.warning('请先在左侧选择开立科室');
    return;
  }
  if (!selectedRows.value.length) {
    ElMessage.warning('请先勾选要复制的规则');
    return;
  }
  copiedRuleTemplates.value = toCopiedTemplates(selectedRows.value);
  copiedFromOrgName.value = currentOrgName.value;
  ElMessage.success(
    `已复制 ${copiedRuleTemplates.value.length} 条规则（来源：${currentOrgName.value}）`,
  );
}

/** 将剪贴板规则以新增方式粘贴到当前科室 */
function handlePaste() {
  if (!currentOrgId.value) {
    ElMessage.warning('请先在左侧选择目标科室');
    return;
  }
  if (!copiedRuleTemplates.value.length) {
    ElMessage.warning('请先在其他科室勾选规则并点击「复制选中配置」');
    return;
  }
  const existingKeys = new Set(draftRows.value.map((row) => buildRuleConfigKey(row)));
  let addedCount = 0;
  let skippedCount = 0;
  // 逐条按新增方式写入当前科室草稿；同条件不同药房可并存，仅跳过条件+药房全同
  for (const template of copiedRuleTemplates.value) {
    const key = buildRuleConfigKey(template);
    if (existingKeys.has(key)) {
      skippedCount += 1;
      continue;
    }
    const timeRange = resolveEffectiveTimeRange(template.startTime, template.endTime);
    draftRows.value.push({
      _clientKey: nextClientKey(),
      organizationId: currentOrgId.value,
      itemTable: template.itemTable,
      distributionCategoryCode: template.distributionCategoryCode,
      itemDefinitionId: template.itemDefinitionId,
      itemDefinitionName: template.itemDefinitionName,
      typeCode: template.typeCode,
      methodCode: template.methodCode,
      defLocationId: template.defLocationId,
      startTime: timeRange.startTime,
      endTime: timeRange.endTime,
    });
    existingKeys.add(key);
    addedCount += 1;
  }
  if (!addedCount) {
    ElMessage.warning('粘贴完成：目标科室已存在相同条件且同取药药房的规则，未新增任何行');
    return;
  }
  normalizePriorities(draftRows.value);
  const sourceHint = copiedFromOrgName.value ? `（来源：${copiedFromOrgName.value}）` : '';
  const skipHint = skippedCount ? `，跳过重复 ${skippedCount} 条` : '';
  ElMessage.success(`已粘贴新增 ${addedCount} 条规则${sourceHint}${skipHint}，请核对后保存`);
}

/** 批量删除勾选规则 */
async function handleBatchDelete() {
  if (!selectedRows.value.length) {
    ElMessage.warning('请先勾选要删除的规则');
    return;
  }
  const keys = new Set(selectedRows.value.map((row) => row._clientKey));
  draftRows.value = draftRows.value.filter((row) => !keys.has(row._clientKey));
  normalizePriorities(draftRows.value);
  await clearSelection();
  ElMessage.success('已删除选中规则，请保存配置');
}

/** 删除单行规则 */
function handleRemoveRow(row: DraftRow) {
  draftRows.value = draftRows.value.filter((item) => item._clientKey !== row._clientKey);
  normalizePriorities(draftRows.value);
}

/** 放弃未保存修改 */
async function handleDiscardChanges() {
  if (!isDirty.value) {
    return;
  }
  try {
    await ElMessageBox.confirm('确认放弃当前科室的全部未保存修改吗？', '放弃修改', {
      type: 'warning',
    });
    await loadRulesForCurrentOrg();
  } catch {
    // 取消
  }
}

/** 整科覆盖保存 */
async function handleSaveAll() {
  if (!currentOrgId.value) {
    ElMessage.warning('请先选择开立科室');
    return;
  }
  const draftSnapshot = [...draftRows.value];
  for (const row of draftSnapshot) {
    if (!validateRow(row)) {
      return;
    }
  }
  if (!validateNoDuplicateRules(draftSnapshot)) {
    return;
  }
  // 保存时按竞争组聚拢并重算全局 priority，编辑过程保持用户当前行序
  const rows = sortRowsByPriorityGroup(draftSnapshot);
  normalizePriorities(rows);
  loading.value = true;
  try {
    if (USE_SERVICE_LOCATION_MOCK) {
      await new Promise((resolve) => setTimeout(resolve, 300));
      saveMockRulesByOrganization(currentOrgId.value, rows);
    } else {
      await saveServiceLocationConfigApi({
        organizationId: currentOrgId.value,
        items: rows.map((row) => ({
          itemTable: row.itemTable ?? '',
          distributionCategoryCode: row.distributionCategoryCode ?? '',
          defLocationId: row.defLocationId ?? '',
          itemDefinitionId: row.itemDefinitionId,
          typeCode: row.typeCode,
          methodCode: row.methodCode,
          startTime: row.startTime,
          endTime: row.endTime,
          priority: row.priority ?? 1,
          displayOrder: row.displayOrder,
        })),
      });
    }
    await loadRulesForCurrentOrg();
    ElMessage.success('配置已保存（整科覆盖）');
  } catch {
    ElMessage.error('保存失败，请稍后重试');
  } finally {
    loading.value = false;
  }
}

onMounted(async () => {
  await initPage();
});

onActivated(() => {
  if (currentOrgId.value) {
    loadRulesForCurrentOrg();
  }
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <div class="flex h-full min-h-0 gap-3">
      <aside
        class="flex w-64 min-w-[220px] shrink-0 flex-col border-r border-[var(--el-border-color-light)] pr-2"
      >
        <div class="mb-2 font-semibold text-[var(--el-text-color-primary)]">开立科室</div>
        <div v-loading="treeLoading" class="min-h-0 flex-1 overflow-auto">
          <ElTree
            :data="orgTree"
            node-key="id"
            :props="{ label: 'name', children: 'children' }"
            highlight-current
            default-expand-all
            :expand-on-click-node="false"
            @node-click="handleOrgNodeClick"
          />
        </div>
      </aside>

      <section class="slt-panel min-w-0 flex-1">
        <div class="slt-panel__head flex flex-wrap items-center justify-between gap-2">
          <div class="flex flex-wrap items-center gap-2">
            <span class="font-semibold text-[var(--el-text-color-primary)]">
              {{ currentOrgName || '未选择科室' }}
            </span>
            <ElTag v-if="currentOrgId && isDirty" type="warning">未保存</ElTag>
            <ElTag v-else-if="currentOrgId" type="success">已同步</ElTag>
            <ElTag v-if="hasCopiedRules" type="info">
              已复制 {{ copiedRuleTemplates.length }} 条{{
                copiedFromOrgName ? `（${copiedFromOrgName}）` : ''
              }}
            </ElTag>
          </div>
          <ElButton :disabled="!currentOrgId || !isDirty" @click="handleDiscardChanges">
            放弃修改
          </ElButton>
        </div>

        <p class="slt-panel__desc m-0 text-sm text-[var(--el-text-color-regular)]">
          按发放类别配置取药药房；可通过「添加指定物品」为单个药品/耗材单独配置。可勾选规则后从其他科室复制，再切换到目标科室粘贴新增。匹配从细到粗：具体物品
          → 耗材种类 → 用法 → 仅发放类别。左侧「优先级」只在同一匹配条件配了多个药房时有意义（1
          先试，无库存再试 2）；不同品类/种类互不竞争，通常都是
          1。耗材日常用「种类」拆房，单品仅作例外；「不限种类」作大类兜底，勿与种类行同房重复配置。
        </p>

        <L2ListShell
          class="slt-table min-h-0 flex-1"
          :total="draftRows.length"
          :page-no="queryParams.pageNo"
          :page-size="queryParams.pageSize || 20"
          :page-sizes="[10, 20, 50]"
          @pagination="handlePagination"
        >
          <template #toolbar>
            <ElButton
              type="primary"
              :icon="Plus"
              :disabled="!currentOrgId"
              @click="handleAddCategoryRule"
            >
              添加新项目
            </ElButton>
            <ElButton
              type="primary"
              plain
              :icon="Plus"
              :disabled="!currentOrgId"
              :loading="loading"
              @click="handleSaveAll"
            >
              保存配置
            </ElButton>
            <ElButton
              plain
              :icon="CopyDocument"
              :disabled="!currentOrgId || !selectedRows.length"
              @click="handleCopySelected"
            >
              复制选中配置
            </ElButton>
            <ElButton
              plain
              :icon="DocumentCopy"
              :disabled="!currentOrgId || !hasCopiedRules"
              @click="handlePaste"
            >
              粘贴
            </ElButton>
            <ElButton
              type="danger"
              plain
              :icon="Delete"
              :disabled="!currentOrgId || !selectedRows.length"
              @click="handleBatchDelete"
            >
              批量删除
            </ElButton>
            <ElButton plain :icon="Plus" :disabled="!currentOrgId" @click="handleOpenAddItemDialog">
              添加指定物品
            </ElButton>
          </template>

          <ElTable
            ref="elTableRef"
            v-loading="loading"
            class="h-full slt-el-table"
            height="100%"
            :data="pagedDraftRows"
            border
            stripe
            row-key="_clientKey"
            empty-text="--"
            :header-cell-style="{
              background: '#f5f7fa',
              color: '#303133',
              fontWeight: '600',
              borderColor: '#b0b5bf',
            }"
            :cell-style="{ borderColor: '#b0b5bf' }"
            @selection-change="handleSelectionChange"
          >
            <ElTableColumn type="selection" width="48" align="center" fixed="left" />
            <ElTableColumn label="优先级" width="64" align="center">
              <template #default="{ row }">
                <span class="slt-priority-badge">{{ resolveGroupPriority(row) ?? '--' }}</span>
              </template>
            </ElTableColumn>
            <ElTableColumn label="物品类型" min-width="110" align="center">
              <template #default="{ row }">
                <span v-if="isItemSpecificRule(row)" class="slt-readonly-cell">
                  {{ optionLabel(itemTableOptions, row.itemTable) }}
                </span>
                <ElSelect
                  v-else
                  v-model="row.itemTable"
                  placeholder="必选"
                  class="cell-control"
                  @change="handleItemTableChange(row)"
                >
                  <ElOption
                    v-for="item in itemTableOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </ElSelect>
              </template>
            </ElTableColumn>
            <ElTableColumn label="发放类别" min-width="110" align="center">
              <template #default="{ row }">
                <span v-if="isItemSpecificRule(row)" class="slt-readonly-cell">
                  {{
                    optionLabel(
                      categoryOptionsForItemTable(row.itemTable),
                      row.distributionCategoryCode,
                    )
                  }}
                </span>
                <ElSelect
                  v-else
                  :key="`${row._clientKey}-${row.itemTable ?? ''}`"
                  v-model="row.distributionCategoryCode"
                  :disabled="!row.itemTable"
                  :placeholder="row.itemTable ? '必选' : '请先选择物品类型'"
                  class="cell-control"
                  @change="handleDistributionCategoryChange(row)"
                >
                  <ElOption
                    v-for="item in categoryOptionsForItemTable(row.itemTable)"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </ElSelect>
              </template>
            </ElTableColumn>
            <ElTableColumn label="具体物品" min-width="120" align="center">
              <template #default="{ row }">
                <span v-if="isItemSpecificRule(row)" class="slt-readonly-cell">
                  {{ row.itemDefinitionName || row.itemDefinitionId || '--' }}
                </span>
                <span v-else class="slt-readonly-cell slt-readonly-cell--muted">
                  {{ isMedicationItemTable(row.itemTable) || row.itemTable ? '全部' : '--' }}
                </span>
              </template>
            </ElTableColumn>
            <ElTableColumn label="耗材种类" min-width="100" align="center">
              <template #default="{ row }">
                <span
                  v-if="isItemSpecificRule(row) || !isDeviceItemTable(row.itemTable)"
                  class="slt-readonly-cell"
                  :class="{ 'slt-readonly-cell--muted': !isDeviceItemTable(row.itemTable) }"
                >
                  {{ typeCodeReadonlyText(row) }}
                </span>
                <ElSelect
                  v-else
                  v-model="row.typeCode"
                  clearable
                  placeholder="不限种类"
                  class="cell-control"
                >
                  <ElOption
                    v-for="item in deviceTypeCodeOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </ElSelect>
              </template>
            </ElTableColumn>
            <ElTableColumn label="给药途径" min-width="100" align="center">
              <template #default="{ row }">
                <span
                  v-if="
                    isItemSpecificRule(row) ||
                    !isMedicationItemTable(row.itemTable) ||
                    !row.distributionCategoryCode
                  "
                  class="slt-readonly-cell"
                  :class="{
                    'slt-readonly-cell--muted':
                      !isMedicationItemTable(row.itemTable) || !row.distributionCategoryCode,
                  }"
                >
                  {{ methodCodeReadonlyText(row) }}
                </span>
                <ElSelect
                  v-else
                  v-model="row.methodCode"
                  clearable
                  placeholder="不限"
                  class="cell-control"
                >
                  <ElOption
                    v-for="item in methodOptionsForRow(row)"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </ElSelect>
              </template>
            </ElTableColumn>
            <ElTableColumn label="取药药房" min-width="120" align="center">
              <template #default="{ row }">
                <ElSelect
                  v-model="row.defLocationId"
                  filterable
                  placeholder="取药药房"
                  class="cell-control"
                >
                  <ElOption
                    v-for="item in defLocationSelectOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </ElSelect>
              </template>
            </ElTableColumn>
            <ElTableColumn label="生效时段" min-width="220" align="center">
              <template #default="{ row }">
                <div class="slt-time-row">
                  <ElInput
                    v-model="row.startTime"
                    clearable
                    placeholder="HH:mm:ss"
                    class="slt-time-input"
                  />
                  <span class="slt-time-sep">~</span>
                  <ElInput
                    v-model="row.endTime"
                    clearable
                    placeholder="HH:mm:ss"
                    class="slt-time-input"
                  />
                </div>
              </template>
            </ElTableColumn>
            <ElTableColumn label="操作" width="168" align="center" fixed="right">
              <template #default="{ row }">
                <div class="slt-row-actions">
                  <ElButton
                    link
                    type="primary"
                    :disabled="!canMoveRowUp(row)"
                    @click="handleMoveRow(row, -1)"
                  >
                    上移
                  </ElButton>
                  <ElButton
                    link
                    type="primary"
                    :disabled="!canMoveRowDown(row)"
                    @click="handleMoveRow(row, 1)"
                  >
                    下移
                  </ElButton>
                  <ElButton link type="danger" @click="handleRemoveRow(row)">删除</ElButton>
                </div>
              </template>
            </ElTableColumn>
          </ElTable>
        </L2ListShell>
      </section>
    </div>

    <AddItemRuleDialog
      v-model:visible="addItemDialogVisible"
      :organization-id="currentOrgId"
      :item-table-options="itemTableOptions"
      :medication-category-options="medicationCategoryOptions"
      :device-category-options="deviceCategoryOptions"
      @confirm="handleAddItemRuleConfirm"
    />
  </Page>
</template>

<style scoped lang="scss">
.slt-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 0;
}

.slt-panel__head,
.slt-panel__desc {
  flex-shrink: 0;
}

.slt-table {
  flex: 1;
  min-width: 0;
  width: 100%;

  :deep(.cell-control) {
    width: 100%;
  }

  :deep(.slt-el-table .el-table__cell) {
    overflow: visible;
  }
}

.slt-priority-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 24px;
  height: 24px;
  padding: 0 6px;
  border-radius: 12px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.slt-row-actions {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  justify-content: center;
  gap: 0 2px;
  white-space: nowrap;
}

.slt-readonly-cell {
  display: inline-block;
  width: 100%;
  padding: 0 4px;
  color: var(--el-text-color-primary);
  word-break: break-all;
}

.slt-readonly-cell--muted {
  color: var(--el-text-color-regular);
}

.slt-time-row {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 100%;
  padding-inline: 8px;
  box-sizing: border-box;
}

.slt-time-input {
  flex: 1;
  min-width: 0;
  max-width: 168px;
}

.slt-time-sep {
  color: var(--el-text-color-regular);
  flex-shrink: 0;
}
</style>
