import { ElMessageBox } from 'element-plus';

import type { EmrCanvasDraftRecord } from './emr-draft-store';
import { asDraftId } from './use-emr-local-draft';

function sameJson(a: unknown, b: unknown): boolean {
  try {
    return JSON.stringify(a ?? null) === JSON.stringify(b ?? null);
  } catch {
    return false;
  }
}

export type OfferRestoreLocalDraftResult = 'restore' | 'discard' | 'skip';

/**
 * 打开文书后询问是否恢复本机草稿。
 * - 串患者/串就诊 → 视为无效并 discard（由调用方删盘）
 * - 与当前纸面相同 → discard
 * - 否则弹窗：恢复 / 丢弃
 */
export async function offerRestoreLocalDraft(options: {
  draft: EmrCanvasDraftRecord | null | undefined;
  currentPatientId: string | number | null | undefined;
  currentEncounterId: string | number | null | undefined;
  /** 当前已载入的正文（服务端或模板） */
  currentContent: unknown;
}): Promise<OfferRestoreLocalDraftResult> {
  const draft = options.draft;
  if (!draft?.content) return 'skip';

  const patientId = asDraftId(options.currentPatientId);
  const encounterId = asDraftId(options.currentEncounterId);
  const draftPatient = asDraftId(draft.patientId);
  const draftEncounter = asDraftId(draft.encounterId);

  if (draftPatient && patientId && draftPatient !== patientId) {
    return 'discard';
  }
  if (draftEncounter && encounterId && draftEncounter !== encounterId) {
    return 'discard';
  }

  if (sameJson(draft.content, options.currentContent)) {
    return 'discard';
  }

  try {
    await ElMessageBox.confirm(
      '检测到本机未保存的病历草稿，是否恢复到编辑器？\n（丢弃后不可找回本机这份草稿）',
      '恢复未保存草稿',
      {
        type: 'warning',
        confirmButtonText: '恢复草稿',
        cancelButtonText: '丢弃草稿',
        distinguishCancelAndClose: true,
      },
    );
    return 'restore';
  } catch (action) {
    // cancel / close → 丢弃
    if (action === 'cancel' || action === 'close') {
      return 'discard';
    }
    return 'skip';
  }
}
