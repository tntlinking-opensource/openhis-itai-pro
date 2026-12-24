import { inject } from 'vue';

import {
  ENSURE_CHARGE_PRODUCING_WRITE_KEY,
  ENSURE_CLINICAL_RECEPTION_KEY,
} from './clinical-reception-context';

/**
 * 医生站临床子页通用接诊守卫。
 *
 * - `ensureReceptionBeforeClinicalWork`：仅接诊/切在诊（病历、诊断、日志等）
 * - `ensureBeforeChargeProducingWrite`：接诊 + 有效期（开立/签发等会产生收费项的写）
 */
export function useEnsureClinicalReception() {
  const ensureClinicalReception = inject(ENSURE_CLINICAL_RECEPTION_KEY, undefined);
  const ensureChargeProducingWrite = inject(ENSURE_CHARGE_PRODUCING_WRITE_KEY, undefined);

  /** 未接诊则写库接诊；已接诊则切「在诊」并选中当前患者（不过有效期） */
  async function ensureReceptionBeforeClinicalWork(): Promise<boolean> {
    if (ensureClinicalReception) {
      return ensureClinicalReception();
    }
    return true;
  }

  /**
   * 开立/签发等收费写入口：先过 BR-DOR-012，再走接诊守卫。
   * 未提供收费守卫时回落为仅接诊（兼容非医生站宿主）。
   */
  async function ensureBeforeChargeProducingWrite(): Promise<boolean> {
    if (ensureChargeProducingWrite) {
      return ensureChargeProducingWrite();
    }
    return ensureReceptionBeforeClinicalWork();
  }

  return { ensureReceptionBeforeClinicalWork, ensureBeforeChargeProducingWrite };
}
