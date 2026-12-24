/**
 * 住院医生站是否允许多人页签同时打开。
 *
 * 主线默认 true：顶栏多开，各患者保留自己的病历和功能页。
 * 院点若需同时只看一名患者，可在 overrides 覆盖为 false。
 *
 * 须以 `#/views/inpatient/doctor-station/inpatient-doctor-multi-session.config` 导入，相对路径不走院点 override。
 */
export const INPATIENT_DOCTOR_MULTI_SESSION_ENABLED = true;
