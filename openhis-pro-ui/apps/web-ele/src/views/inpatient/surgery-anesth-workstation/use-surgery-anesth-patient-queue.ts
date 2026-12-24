/**
 * 手麻工作站左侧队列：手麻科室勾选（类护士站病区）+ 关键字防抖 + 手术门槛 + 在院/离院。
 * 分页对齐护士站：pageSize=50，首页先回写再并行拉剩余页，避免单次 200 行 enrich 卡顿。
 */
import type {
  PageSurgeryAnesthWorkstationPatientQueueRequest,
  PageSurgeryAnesthWorkstationPatientQueueResponse,
  SurgeryAnesthOrganizationOption,
  SurgeryAnesthStayScope,
  SurgeryAnesthWorkstationPatientQueueItemDto,
} from '#/api/inpatient/surgery-anesth-workstation/surgery-anesth-workstation.types';

import { computed, ref } from 'vue';

import { useDebounceFn } from '@vueuse/core';

import { isPatientAdmittedToday } from '#/utils/inpatient/is-patient-admitted-today';

export type SurgeryAnesthScopeFilter = 'scoped' | 'all';

/** 队列入院日筛选：全部 / 仅今日入院（本地过滤，不重拉；对齐住院医生站）。 */
export type SurgeryAnesthAdmissionFilter = 'all' | 'today';

/** 与护士站 QUEUE_PAGE_SIZE 同口径，降低单页诊断/余额 enrich 压力。 */
const QUEUE_PAGE_SIZE = 50;

/** 在院范围码（与后端 SurgeryAnesthWorkstationStayScope 一致）。 */
export const SURGERY_ANESTH_STAY_SCOPE = {
  IN_HOSPITAL: 'IN_HOSPITAL',
  NOT_IN_HOSPITAL: 'NOT_IN_HOSPITAL',
} as const satisfies Record<string, SurgeryAnesthStayScope>;

export interface UseSurgeryAnesthPatientQueueOptions {
  /** 拉取手麻科室选项。 */
  listOrganizations: () => Promise<SurgeryAnesthOrganizationOption[]>;
  /** 分页患者队列。 */
  pagePatientQueue: (
    body: PageSurgeryAnesthWorkstationPatientQueueRequest,
  ) => Promise<PageSurgeryAnesthWorkstationPatientQueueResponse>;
}

/**
 * 手麻工作站患者队列状态与加载。
 *
 * @param options HTTP 注入
 */
export function useSurgeryAnesthPatientQueue(options: UseSurgeryAnesthPatientQueueOptions) {
  const orgOptions = ref<SurgeryAnesthOrganizationOption[]>([]);
  const selectedOrganizationIds = ref<string[]>([]);
  const keyword = ref('');
  /** scoped=按站别手术门槛；all=全部患者。 */
  const scopeFilter = ref<SurgeryAnesthScopeFilter>('scoped');
  /** 在院范围：默认在科（对齐护士站「在科」，不含待入科）。 */
  const stayScope = ref<SurgeryAnesthStayScope>(SURGERY_ANESTH_STAY_SCOPE.IN_HOSPITAL);
  /** 入院日筛选：全部 / 今日入院（本地过滤，不重拉）。 */
  const admissionFilter = ref<SurgeryAnesthAdmissionFilter>('all');
  const queueRows = ref<SurgeryAnesthWorkstationPatientQueueItemDto[]>([]);
  const queueLoading = ref(false);
  const orgsLoaded = ref(false);
  const selectedEncounterId = ref('');
  const filterPanelExpanded = ref(true);
  /** 递增世代：搜索/切换筛选时丢弃过期分页回写。 */
  let queueFetchGeneration = 0;

  const hasNoOrgConfigured = computed(
    () => orgsLoaded.value && orgOptions.value.length === 0,
  );
  /** 展示队列：今日入院时按 startTime 本地过滤（对齐医生站）。 */
  const displayedQueueRows = computed(() => {
    if (admissionFilter.value !== 'today') {
      return queueRows.value;
    }
    return queueRows.value.filter((row) => isPatientAdmittedToday(row));
  });
  const totalPatientCount = computed(() => displayedQueueRows.value.length);
  const surgeryAnesthOrgCount = computed(() => orgOptions.value.length);

  /**
   * 组装队列请求公共字段（不含 pageNo）。
   */
  function buildQueueRequestBase(): Omit<
    PageSurgeryAnesthWorkstationPatientQueueRequest,
    'pageNo'
  > {
    return {
      pageSize: QUEUE_PAGE_SIZE,
      keyword: keyword.value.trim() || undefined,
      organizationIds:
        selectedOrganizationIds.value.length > 0
          ? selectedOrganizationIds.value
          : undefined,
      includeAllPatients: scopeFilter.value === 'all' ? true : undefined,
      stayScope: stayScope.value,
    };
  }

  /**
   * 多页拉取队列（首页先回写，其余页并行；对齐护士站 fetchAllPatientQueueRows）。
   *
   * @param onPage 累计行渐进回写；过期世代由调用方忽略
   */
  async function fetchAllPatientQueueRows(
    onPage?: (rows: SurgeryAnesthWorkstationPatientQueueItemDto[]) => void,
  ): Promise<SurgeryAnesthWorkstationPatientQueueItemDto[]> {
    const requestBase = buildQueueRequestBase();
    const firstRes = await options.pagePatientQueue({ ...requestBase, pageNo: 1 });
    const rows: SurgeryAnesthWorkstationPatientQueueItemDto[] = [
      ...(firstRes.content ?? []),
    ];
    const totalCount = Number(firstRes.totalCount ?? rows.length);
    onPage?.(rows.slice());
    if (rows.length >= totalCount || (firstRes.content?.length ?? 0) === 0) {
      return rows;
    }
    const totalPages = Math.ceil(totalCount / QUEUE_PAGE_SIZE);
    const pageNos = Array.from({ length: totalPages - 1 }, (_, i) => i + 2);
    try {
      const restPages = await Promise.all(
        pageNos.map((pageNo) =>
          options.pagePatientQueue({ ...requestBase, pageNo }),
        ),
      );
      for (const res of restPages) {
        for (const row of res.content ?? []) {
          rows.push(row);
        }
        onPage?.(rows.slice());
      }
    } catch {
      // 后续页失败保留已拉到的行（与护士站一致）
    }
    return rows;
  }

  /**
   * 加载手麻科室并默认全选（对齐护士站默认全选病区）。
   */
  async function loadOrganizations() {
    try {
      const rows = await options.listOrganizations();
      orgOptions.value = rows ?? [];
      selectedOrganizationIds.value = orgOptions.value
        .map((o) => String(o.value ?? '').trim())
        .filter((id) => id.length > 0);
    } catch {
      orgOptions.value = [];
      selectedOrganizationIds.value = [];
    } finally {
      orgsLoaded.value = true;
    }
  }

  /**
   * 拉取患者队列（失败不清选中以外的拦截器 toast）。
   */
  async function loadPatientQueue() {
    if (hasNoOrgConfigured.value) {
      queueRows.value = [];
      selectedEncounterId.value = '';
      return;
    }
    const generation = ++queueFetchGeneration;
    queueLoading.value = true;
    try {
      const rows = await fetchAllPatientQueueRows((accumulated) => {
        // 过期请求不渐进回写，避免筛选切换时闪旧数据
        if (generation !== queueFetchGeneration) {
          return;
        }
        queueRows.value = accumulated;
      });
      if (generation !== queueFetchGeneration) {
        return;
      }
      queueRows.value = rows;
      if (
        selectedEncounterId.value &&
        !queueRows.value.some((r) => String(r.encounterId) === selectedEncounterId.value)
      ) {
        selectedEncounterId.value = '';
      }
    } catch {
      if (generation === queueFetchGeneration) {
        queueRows.value = [];
      }
    } finally {
      if (generation === queueFetchGeneration) {
        queueLoading.value = false;
      }
    }
  }

  const debouncedLoadPatientQueue = useDebounceFn(() => {
    void loadPatientQueue();
  }, 300);

  /**
   * 工作台首次进入：科室 → 队列。
   */
  async function bootstrap() {
    await loadOrganizations();
    await loadPatientQueue();
  }

  /**
   * 关键字变更（防抖拉队列）。
   *
   * @param value 输入值
   */
  function changeKeyword(value: string) {
    keyword.value = value;
    debouncedLoadPatientQueue();
  }

  /**
   * 手麻科室勾选变更。
   *
   * @param value 勾选 id
   */
  function changeOrganizationIds(value: string[]) {
    selectedOrganizationIds.value = value;
    void loadPatientQueue();
  }

  /**
   * 范围分段：有手术/已校 vs 全部。
   *
   * @param value scoped | all
   */
  function changeScopeFilter(value: SurgeryAnesthScopeFilter) {
    scopeFilter.value = value;
    void loadPatientQueue();
  }

  /**
   * 在院范围：在院（在科）vs 离院（已清床）。
   *
   * @param value IN_HOSPITAL | NOT_IN_HOSPITAL
   */
  function changeStayScope(value: SurgeryAnesthStayScope) {
    stayScope.value = value;
    void loadPatientQueue();
  }

  /**
   * 入院日筛选：全部 / 今日入院（本地过滤，不重拉队列）。
   *
   * @param value all | today
   */
  function changeAdmissionFilter(value: SurgeryAnesthAdmissionFilter) {
    admissionFilter.value = value;
  }

  /** 折叠/展开手麻科室筛选条。 */
  function toggleFilterPanel() {
    filterPanelExpanded.value = !filterPanelExpanded.value;
  }

  /**
   * 重置筛选并重拉。
   */
  async function refreshFilters() {
    keyword.value = '';
    scopeFilter.value = 'scoped';
    stayScope.value = SURGERY_ANESTH_STAY_SCOPE.IN_HOSPITAL;
    admissionFilter.value = 'all';
    await loadOrganizations();
    await loadPatientQueue();
  }

  /**
   * 单选患者卡片。
   *
   * @param encounterId 就诊主键字符串
   */
  function selectPatient(encounterId: string) {
    const id = String(encounterId ?? '').trim();
    if (!id) {
      return;
    }
    selectedEncounterId.value = id;
  }

  return {
    admissionFilter,
    bootstrap,
    changeAdmissionFilter,
    changeKeyword,
    changeOrganizationIds,
    changeScopeFilter,
    changeStayScope,
    displayedQueueRows,
    filterPanelExpanded,
    hasNoOrgConfigured,
    keyword,
    loadPatientQueue,
    orgOptions,
    queueLoading,
    queueRows,
    refreshFilters,
    scopeFilter,
    selectPatient,
    selectedEncounterId,
    selectedOrganizationIds,
    stayScope,
    surgeryAnesthOrgCount,
    toggleFilterPanel,
    totalPatientCount,
  };
}
