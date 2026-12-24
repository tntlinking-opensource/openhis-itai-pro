/**
 * 门诊半退产品能力开关（医生申请弹窗行级/数量半退 + 款台半退 Tab）。
 *
 * 产品默认 false：未显式开启半退的院点前端无入口，全退路径与历史一致。
 * 需开半退的院点在 projects 下对应院点的 overrides 中置 true（如通辽）。
 * 导入请走应用内 views 路径（半退 feature config），勿改成相对路径散落引用。
 */
export const OUTPATIENT_HALF_REFUND_ENABLED = false;
