import type { AdviceRowItem } from '../../advice/services/advice.types';

import type {
  DoctorStationAdviceDraftLineRequest,
  DoctorStationAdviceResourceKeyDto,
  DoctorStationAdviceRowDto,
} from '#/api/doctor-station/advice.types';
import type { ServiceApplyPrintMeta } from '#/utils/print/print-service-apply';
import type { ServiceApplyPatientSummary } from '../service-apply.types';

import { computed, onActivated, onDeactivated, ref, watch, type Ref } from 'vue';

import { ElMessage } from 'element-plus';

import {
  buildServiceApplyDocumentBoard,
  inferServiceApplyKindFromAdviceRow,
  isServiceApplyBloodCollectionFeeRow,
  type ServiceApplyDocumentGroup,
} from '../service-apply-doc-groups';

import {
  httpListDoctorStationAdvice,
  httpWithdrawDoctorStationAdviceBatch,
} from '#/api/doctor-station/advice.http';
import { useEnsureClinicalReception } from '#/components/doctor-station';
import {
  runOpDetailAuditGate,
  type DetailAuditRemindDialogExpose,
} from '#/chs/composables/use-detail-audit-gate';
import { pickFirstInsuranceContract } from '#/chs/utils/resolve-insurance-contract-bus-no';
import { notifyEncounterFeeRefresh } from '#/components/outpatient/encounter-fee-summary';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { resolveUserFacingApiMessage } from '#/utils/format/api-message';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { isStaleCrossRoleError } from '#/utils/http/stale-cross-role-error';
import { printServiceApplyFromAdviceRows } from '#/utils/print/print-service-apply';

import { saveAdviceDraftBatchDirect } from '../../advice/services/advice-draft-save.service';
import {
  buildServiceApplyBoundConsumableDeleteLines,
  copyServiceApplyFormsAsNewDraft,
  expandServiceApplyResourceTargetsWithBinds,
  loadServiceApplyAdviceRowItems,
  signServiceApplyDraftAdviceRowsWithBind,
} from '../service-apply.service';
import {
  filterServiceApplyFormAdviceRows,
  flattenAdviceRowsForResourceOps,
  getAdviceChargeStatusTagType,
  getAdviceStatusTagClass,
  getAdviceStatusTagType,
  mergeMedicationAdviceRowsForListDisplay,
} from '../../advice/services/advice-list';
import {
  productTableNameForAdviceRow,
  rowLooksDeletable,
  rowLooksDraft,
  rowLooksDraftForSign,
  rowLooksWithdrawable,
} from '../../advice/services/advice-row';

export interface UseServiceApplyTabProps {
  encounterId?: string;
  patientId?: string;
  serviceApplyPatient?: ServiceApplyPatientSummary;
  serviceApplyPrintMeta?: ServiceApplyPrintMeta;
  /** 门诊 / 住院：列表签发与绑定解析 HTTP */
  stationScope?: 'inpatient' | 'outpatient';
}

/** 门诊医生站「申请单」页签：检验/检查申请列表、签发/撤回/删除与打印 */
export function useServiceApplyTab(
  props: UseServiceApplyTabProps,
  options?: { detailAuditDialogRef?: Ref<DetailAuditRemindDialogExpose | null> },
) {
  const { ensureBeforeChargeProducingWrite } = useEnsureClinicalReception();
  const detailAuditDialogRef = options?.detailAuditDialogRef;
  const rows = ref<AdviceRowItem[]>([]);
  /** 就诊全量医嘱（含绑定耗材），供申请单聚组展示子行 */
  const allAdviceRowsForBind = ref<AdviceRowItem[]>([]);
  const tableSelection = ref<AdviceRowItem[]>([]);
  const listLoading = ref(false);
  const mutationLoading = ref(false);
  const printLoading = ref(false);

  const tableLoading = computed(() => listLoading.value || mutationLoading.value);

  /** 申请单页签展示板：单据卡片 + 多检验单时单独采血费 */
  const documentBoard = computed(() =>
    buildServiceApplyDocumentBoard(rows.value, allAdviceRowsForBind.value),
  );

  /** 按申请单号聚组后的单据列表（检验/检查同页） */
  const documentGroups = computed<ServiceApplyDocumentGroup[]>(
    () => documentBoard.value.groups,
  );

  /**
   * 采血费单独列在页签下方，可单独勾选撤回/删除。
   */
  const standaloneBloodCollectionFees = computed(
    () => documentBoard.value.standaloneBloodCollectionFees,
  );

  /** 清空已选申请单 */
  function clearTableSelection() {
    tableSelection.value = [];
  }

  /** 判断整张申请单是否已全部选中 */
  function isDocumentGroupSelected(group: ServiceApplyDocumentGroup): boolean {
    if (group.lines.length === 0) {
      return false;
    }
    const selectedKeys = new Set(tableSelection.value.map((row) => row.key));
    return group.lines.every((line) => selectedKeys.has(line.key));
  }

  /** 采血费行是否已勾选 */
  function isBloodCollectionFeeSelected(feeRow: AdviceRowItem): boolean {
    const key = String(feeRow.key ?? '').trim();
    if (!key) {
      return false;
    }
    return tableSelection.value.some((row) => row.key === key);
  }

  /** 切换整张申请单的选中状态 */
  function toggleDocumentGroupSelection(group: ServiceApplyDocumentGroup) {
    if (isDocumentGroupSelected(group)) {
      const removeKeys = new Set(group.lines.map((line) => line.key));
      tableSelection.value = tableSelection.value.filter((row) => !removeKeys.has(row.key));
      return;
    }
    const selectedKeys = new Set(tableSelection.value.map((row) => row.key));
    const next = [...tableSelection.value];
    for (const line of group.lines) {
      if (!selectedKeys.has(line.key)) {
        next.push(line);
      }
    }
    tableSelection.value = next;
  }

  /** 切换单独采血费勾选 */
  function toggleBloodCollectionFeeSelection(feeRow: AdviceRowItem) {
    const key = String(feeRow.key ?? '').trim();
    if (!key) {
      return;
    }
    if (isBloodCollectionFeeSelected(feeRow)) {
      tableSelection.value = tableSelection.value.filter((row) => row.key !== key);
      return;
    }
    tableSelection.value = [...tableSelection.value, feeRow];
  }

  /** 选中行拆成申请单主行 / 采血费行 */
  function splitSelectionMainAndBloodFee(selected: AdviceRowItem[]): {
    bloodFeeRows: AdviceRowItem[];
    mainRows: AdviceRowItem[];
  } {
    const bloodFeeRows: AdviceRowItem[] = [];
    const mainRows: AdviceRowItem[] = [];
    for (const row of selected) {
      if (isServiceApplyBloodCollectionFeeRow(row)) {
        bloodFeeRows.push(row);
      } else {
        mainRows.push(row);
      }
    }
    return { bloodFeeRows, mainRows };
  }

  /** 采血费行 → 资源键（单独撤回/删除） */
  function resourceKeysFromBloodFeeRows(
    feeRows: readonly AdviceRowItem[],
  ): DoctorStationAdviceResourceKeyDto[] {
    const out: DoctorStationAdviceResourceKeyDto[] = [];
    const seen = new Set<string>();
    for (const row of feeRows) {
      const requestId = preserveApiIdForRequest(row.requestId) ?? String(row.requestId ?? '').trim();
      const productTableName = productTableNameForAdviceRow(row);
      if (!requestId || !productTableName) {
        continue;
      }
      const dedupe = `${productTableName}:${requestId}`;
      if (seen.has(dedupe)) {
        continue;
      }
      seen.add(dedupe);
      out.push({ requestId, productTableName });
    }
    return out;
  }

  async function withMutationLoading(fn: () => Promise<void>) {
    mutationLoading.value = true;
    try {
      await fn();
    } finally {
      mutationLoading.value = false;
    }
  }

  async function loadApplyFormList() {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      rows.value = [];
      allAdviceRowsForBind.value = [];
      listLoading.value = false;
      return;
    }
    listLoading.value = true;
    try {
      const res = await httpListDoctorStationAdvice({
        encounterId,
        patientId,
        onlyMine: false,
      });
      const { content: list } = parsePagedRowsFromApiData<DoctorStationAdviceRowDto>(res);
      const merged = mergeMedicationAdviceRowsForListDisplay(list);
      allAdviceRowsForBind.value = merged;
      rows.value = filterServiceApplyFormAdviceRows(merged);
      notifyEncounterFeeRefresh();
    } catch {
      rows.value = [];
      allAdviceRowsForBind.value = [];
    } finally {
      listLoading.value = false;
    }
  }

  async function handleSign() {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const receptionOk = await ensureBeforeChargeProducingWrite();
    if (!receptionOk) return;
    const draftRows = flattenAdviceRowsForResourceOps(rows.value).filter((r) =>
      rowLooksDraftForSign(r),
    );
    if (draftRows.length === 0) {
      ElMessage.warning('当前列表没有状态为 DRAFT 的申请单可签发');
      return;
    }
    const stationScope = props.stationScope ?? 'outpatient';
    await withMutationLoading(async () => {
      try {
        await signServiceApplyDraftAdviceRowsWithBind({
          encounterId,
          patientId,
          draftRows,
          stationScope: props.stationScope ?? 'outpatient',
          existingAdviceRows: allAdviceRowsForBind.value,
        });
        const insuranceContract = await pickFirstInsuranceContract(
          draftRows.map((r) => r.contractId),
        );
        if (insuranceContract && detailAuditDialogRef) {
          try {
            const { continued } = await runOpDetailAuditGate({
              params: {
                encounterId,
                contractId: insuranceContract.contractId,
                contractBusNo: insuranceContract.contractBusNo,
                trigScen: '2',
              },
              dialogRef: detailAuditDialogRef,
            });
            if (!continued) {
              const withdrawTargets = expandServiceApplyResourceTargetsWithBinds(
                draftRows,
                await loadServiceApplyAdviceRowItems({
                  encounterId,
                  patientId,
                  stationScope,
                }),
              );
              const withdrawRes = await httpWithdrawDoctorStationAdviceBatch({
                encounterId,
                patientId,
                targets: withdrawTargets,
              });
              if (withdrawRes.success === false) {
                ElMessage.error(
                  String(withdrawRes.message || '').trim() ||
                    '事前提醒要求返回修改，但自动签退失败，请手工签退',
                );
              } else {
                ElMessage.warning('已按事前提醒返回修改，本次签发已自动签退');
              }
              clearTableSelection();
              await loadApplyFormList();
              return;
            }
          } catch (auditError: unknown) {
            try {
              const withdrawTargets = expandServiceApplyResourceTargetsWithBinds(
                draftRows,
                await loadServiceApplyAdviceRowItems({
                  encounterId,
                  patientId,
                  stationScope,
                }),
              );
              await httpWithdrawDoctorStationAdviceBatch({
                encounterId,
                patientId,
                targets: withdrawTargets,
              });
            } catch {
              /* 签退失败时仍抛出审核错误 */
            }
            const msg = auditError instanceof Error ? auditError.message : '事前提醒失败';
            ElMessage.error(`${msg}；已尝试签退本次签发`);
            clearTableSelection();
            await loadApplyFormList();
            return;
          }
        }
        ElMessage.success('签发成功');
        clearTableSelection();
        await loadApplyFormList();
      } catch (error: unknown) {
        // 绑定确认后耗材草稿可能已落库、签发 FIFO 库存不足等仍失败：须刷新，避免列表空白需手刷
        const msg =
          error && typeof error === 'object' && 'message' in error
            ? String((error as { message?: unknown }).message)
            : '签发失败';
        ElMessage.error(msg);
        clearTableSelection();
        await loadApplyFormList();
      }
    });
  }

  async function handleWithdraw() {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const receptionOk = await ensureBeforeChargeProducingWrite();
    if (!receptionOk) return;
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const { bloodFeeRows, mainRows } = splitSelectionMainAndBloodFee(flatSel);
    const withdrawableMains = mainRows.filter((r) => rowLooksWithdrawable(r, rowLooksDraft));
    const withdrawableFees = bloodFeeRows.filter((r) => rowLooksWithdrawable(r, rowLooksDraft));
    // 申请单撤回不自动带走独立采血费；采血费须单独勾选
    const targets = [
      ...expandServiceApplyResourceTargetsWithBinds(withdrawableMains, allAdviceRowsForBind.value, {
        includeIndependentBloodFeeDrafts: false,
      }),
      ...resourceKeysFromBloodFeeRows(withdrawableFees),
    ];
    if (targets.length === 0) {
      ElMessage.warning('请勾选至少一条已签发且可撤回的申请单或采血费');
      return;
    }
    await withMutationLoading(async () => {
      try {
        const res = await httpWithdrawDoctorStationAdviceBatch({
          encounterId,
          patientId,
          targets,
        });
        if (res.success === false) {
          ElMessage.error(resolveUserFacingApiMessage(res.message, '撤回失败'));
          return;
        }
        ElMessage.success(resolveUserFacingApiMessage(res.message, '撤回成功'));
        clearTableSelection();
        await loadApplyFormList();
      } catch (error: unknown) {
        if (isStaleCrossRoleError(error)) {
          await loadApplyFormList();
          return;
        }
        const raw =
          error && typeof error === 'object' && 'message' in error
            ? (error as { message?: unknown }).message
            : '';
        ElMessage.error(resolveUserFacingApiMessage(raw, '撤回失败'));
      }
    });
  }

  /** 勾选申请单整张复制为当前就诊新草稿（与开立医嘱复制同一落库时机） */
  async function handleCopy() {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const selectedKeys = new Set(tableSelection.value.map((row) => row.key));
    const forms = documentGroups.value
      .filter((group) => group.lines.some((line) => selectedKeys.has(line.key)))
      .map((group) => ({
        lines: group.lines.filter((line) => selectedKeys.has(line.key)),
        boundConsumablesByRequestId: group.boundConsumablesByRequestId,
      }));
    if (forms.length === 0) {
      ElMessage.warning('请先勾选要复制的申请单');
      return;
    }
    const receptionOk = await ensureBeforeChargeProducingWrite();
    if (!receptionOk) return;
    await withMutationLoading(async () => {
      try {
        await copyServiceApplyFormsAsNewDraft({
          encounterId,
          patientId,
          stationScope: props.stationScope ?? 'outpatient',
          forms,
        });
        ElMessage.success('已复制');
        clearTableSelection();
        await loadApplyFormList();
      } catch (error: unknown) {
        const msg =
          error && typeof error === 'object' && 'message' in error
            ? String((error as { message?: unknown }).message)
            : '复制失败';
        ElMessage.error(msg);
      }
    });
  }

  async function handleDelete() {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const receptionOk = await ensureBeforeChargeProducingWrite();
    if (!receptionOk) return;
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const { bloodFeeRows, mainRows } = splitSelectionMainAndBloodFee(flatSel);
    const deletableMains = mainRows.filter((r) => rowLooksDeletable(r, rowLooksDraft));
    const deletableFees = bloodFeeRows.filter((r) => rowLooksDeletable(r, rowLooksDraft));
    const lines: DoctorStationAdviceDraftLineRequest[] = [
      ...deletableMains,
      ...deletableFees,
    ].map((row) => {
      const rid = String(row.requestId ?? '').trim();
      const ptn = productTableNameForAdviceRow(row);
      return {
        lineOp: 'DELETE',
        requestId: rid,
        ...(ptn ? { productTableName: ptn } : {}),
      };
    });
    // 申请单删除不自动删独立采血费；采血费须单独勾选
    const bindDeleteLines = buildServiceApplyBoundConsumableDeleteLines(
      deletableMains,
      allAdviceRowsForBind.value,
      { includeIndependentBloodFeeDrafts: false },
    );
    const allDeleteLines = [...lines, ...bindDeleteLines];
    if (allDeleteLines.length === 0) {
      ElMessage.warning('请勾选至少一条可删除的草稿申请单或采血费');
      return;
    }
    await withMutationLoading(async () => {
      try {
        const res = await saveAdviceDraftBatchDirect({
          encounterId,
          patientId,
          lines: allDeleteLines,
        });
        if (res.success === false) {
          ElMessage.error(String(res.message || '').trim() || '删除失败');
          return;
        }
        ElMessage.success('删除成功');
        clearTableSelection();
        await loadApplyFormList();
      } catch (error: unknown) {
        const msg =
          error && typeof error === 'object' && 'message' in error
            ? String((error as { message?: unknown }).message)
            : '删除失败';
        ElMessage.error(msg);
      }
    });
  }

  /**
   * 勾选主行对应的绑定耗材/采血费（含多检验单时页签下方单独采血费）。
   * 供打印并入同张申请单，与导诊 companionLines 同口径。
   */
  function collectServiceApplyPrintCompanionRows(
    selectedMainRows: AdviceRowItem[],
    groups: ServiceApplyDocumentGroup[],
    standaloneBloodFees: AdviceRowItem[],
  ): AdviceRowItem[] {
    const selectedKeys = new Set(selectedMainRows.map((row) => row.key));
    const selectedFormNos = new Set(
      selectedMainRows.map((row) => String(row.applyFormNo ?? '').trim()).filter(Boolean),
    );
    const companions: AdviceRowItem[] = [];
    const seen = new Set<string>();
    const push = (row: AdviceRowItem) => {
      const key = row.key || String(row.requestId ?? '').trim();
      if (!key || seen.has(key)) {
        return;
      }
      seen.add(key);
      companions.push(row);
    };
    for (const group of groups) {
      if (!selectedFormNos.has(group.applyFormNo)) {
        continue;
      }
      for (const line of group.lines) {
        if (!selectedKeys.has(line.key)) {
          continue;
        }
        const requestId =
          preserveApiIdForRequest(line.requestId) ?? String(line.requestId ?? '').trim();
        if (!requestId) {
          continue;
        }
        const bound = group.boundConsumablesByRequestId.get(requestId) ?? [];
        for (const boundRow of bound) {
          push(boundRow);
        }
      }
    }
    // 勾选了检验单时，单独展示的采血费并入打印（挂第一张检验单）
    const hasSelectedLab = selectedMainRows.some(
      (row) => inferServiceApplyKindFromAdviceRow(row) === 'lab',
    );
    if (hasSelectedLab) {
      for (const fee of standaloneBloodFees) {
        push(fee);
      }
    }
    return companions;
  }

  /**
   * 收集当前就诊列表可打印行的 key / requestId（含单独采血费）。
   * 用于挡住 KeepAlive 残留的他患勾选。
   */
  function collectCurrentEncounterPrintIdentity() {
    const keys = new Set<string>();
    const requestIds = new Set<string>();
    // 当前页申请单行 + 展开合并行
    for (const row of flattenAdviceRowsForResourceOps(rows.value)) {
      const key = String(row.key ?? '').trim();
      if (key) {
        keys.add(key);
      }
      const requestId = String(row.requestId ?? '').trim();
      if (requestId) {
        requestIds.add(requestId);
      }
    }
    // 页签下方单独采血费
    for (const fee of standaloneBloodCollectionFees.value) {
      const key = String(fee.key ?? '').trim();
      if (key) {
        keys.add(key);
      }
      const requestId = String(fee.requestId ?? '').trim();
      if (requestId) {
        requestIds.add(requestId);
      }
    }
    return { keys, requestIds };
  }

  /** 勾选行是否属于当前就诊列表（非他患残留）。 */
  function isRowOnCurrentEncounter(
    row: AdviceRowItem,
    identity: { keys: Set<string>; requestIds: Set<string> },
  ): boolean {
    const key = String(row.key ?? '').trim();
    if (key && identity.keys.has(key)) {
      return true;
    }
    const requestId = String(row.requestId ?? '').trim();
    return !!requestId && identity.requestIds.has(requestId);
  }

  /** 打印已签发申请单；仅当前就诊勾选行，禁止他患残留串打。 */
  async function handlePrint() {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('请先选择患者与就诊');
      return;
    }
    const patient = props.serviceApplyPatient;
    if (!patient) {
      ElMessage.warning('缺少患者信息，无法打印申请单');
      return;
    }
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const currentIdentity = collectCurrentEncounterPrintIdentity();
    // Gate：只保留本就诊列表内的已签发行
    const printable = flatSel.filter(
      (row) =>
        row.applyFormNo?.trim() &&
        !rowLooksDraftForSign(row) &&
        isRowOnCurrentEncounter(row, currentIdentity),
    );
    if (printable.length === 0) {
      // 有勾选但全被滤掉 → 多为换患者后残留勾选
      if (flatSel.length > 0) {
        clearTableSelection();
        ElMessage.warning('勾选含其他就诊申请单，已清空，请重新勾选本患者申请单后再打印');
        return;
      }
      ElMessage.warning('请勾选已签发的检验/检查申请单');
      return;
    }
    // 勾选里若混有他患行，丢掉后继续打本就诊，并清掉残留勾选
    if (printable.length < flatSel.filter((row) => row.applyFormNo?.trim()).length) {
      tableSelection.value = tableSelection.value.filter((row) =>
        isRowOnCurrentEncounter(row, currentIdentity),
      );
      ElMessage.warning('已忽略其他就诊的勾选行，仅打印本患者申请单');
    }
    const companionRows = collectServiceApplyPrintCompanionRows(
      printable,
      documentGroups.value,
      standaloneBloodCollectionFees.value,
    );
    printLoading.value = true;
    try {
      const results = await printServiceApplyFromAdviceRows({
        encounterId,
        patientId,
        patient,
        rows: printable,
        companionRows,
        printMeta: props.serviceApplyPrintMeta,
      });
      if (results.some((item) => item.errorCode === 'USER_CANCELLED')) {
        return;
      }
      if (results.length === 0) {
        ElMessage.warning('所选行无法识别为检验/检查申请单');
        return;
      }
      const successCount = results.filter((item) => item.ok).length;
      if (successCount > 0) {
        ElMessage.success(`已提交 ${successCount} 张申请单打印`);
      }
    } finally {
      printLoading.value = false;
    }
  }

  const isTabActive = ref(false);

  // 换患者/换就诊：无条件清勾选，避免 KeepAlive 串打他患申请单
  watch(
    () => [props.encounterId, props.patientId],
    () => {
      clearTableSelection();
      if (!isTabActive.value) {
        return;
      }
      void loadApplyFormList();
    },
  );

  onActivated(() => {
    isTabActive.value = true;
    // 页签重新激活时强制清勾选（换患者时可能未在本页签触发清空）
    clearTableSelection();
    void loadApplyFormList();
  });

  onDeactivated(() => {
    isTabActive.value = false;
  });

  async function reload() {
    await withMutationLoading(async () => {
      await loadApplyFormList();
    });
  }

  return {
    clearTableSelection,
    documentGroups,
    getAdviceChargeStatusTagType,
    getAdviceStatusTagClass,
    getAdviceStatusTagType,
    handleCopy,
    handleDelete,
    handlePrint,
    handleSign,
    handleWithdraw,
    isBloodCollectionFeeSelected,
    isDocumentGroupSelected,
    listLoading,
    mutationLoading,
    printLoading,
    reload,
    rows,
    standaloneBloodCollectionFees,
    tableLoading,
    tableSelection,
    toggleBloodCollectionFeeSelection,
    toggleDocumentGroupSelection,
  };
}

