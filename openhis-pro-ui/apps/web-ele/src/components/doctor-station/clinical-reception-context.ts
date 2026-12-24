import type { InjectionKey } from 'vue';

/**
 * 病历 / 诊断 / 日志等写操作前调用：未接诊则写库接诊；已接诊则仅切到「在诊」并选中。
 * **不含**接诊有效期（BR-DOR-012）——过期仍可改病历等非收费写。
 * 返回 `true` 表示可继续；`false` 表示应中止。
 */
export type EnsureClinicalReceptionFn = () => Promise<boolean>;

export const ENSURE_CLINICAL_RECEPTION_KEY: InjectionKey<EnsureClinicalReceptionFn> = Symbol(
  'doctorStationEnsureClinicalReception',
);

/**
 * 会产生收费项的开立/签发等写操作前调用（医嘱暂存/签发、申请单、中药方等）。
 * 在接诊守卫之上叠加 **BR-DOR-012** 接诊有效期；过期拒绝并提示。
 */
export const ENSURE_CHARGE_PRODUCING_WRITE_KEY: InjectionKey<EnsureClinicalReceptionFn> = Symbol(
  'doctorStationEnsureChargeProducingWrite',
);
