/**
 * 门诊开立药品：空白行是否按「会话上次选择 / 唯一诊断」自动带入诊断。
 *
 * 产品默认 true（与历史一致）。
 * 院点可关：新增开药诊断留空，避免沿用上一张处方诊断；
 * 成组 / 追加 / 输液仍可由上一行显式带入诊断。
 * 诊疗、耗材不读本开关（诊疗仍走会话默认；耗材不绑诊断）。
 *
 * 须以 `#/views/.../advice-medication-session-default-diagnosis.config` 导入，
 * 相对路径不走院点 override。
 */
export const ADVICE_MEDICATION_SESSION_DEFAULT_DIAGNOSIS = true;
