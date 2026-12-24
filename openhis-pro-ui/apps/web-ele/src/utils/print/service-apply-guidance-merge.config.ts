/**
 * 导诊台检查申请单：`mergeByApplyKind` 时是否按 AR 申请单号合打（跨执行科室）。
 *
 * 产品默认 false：同类目仍按执行科室一张（彩超/CT/DR 分科各打）。
 * 院点 override 为 true：与开立侧 CT↔DR 共看同 AR 口径一致，同号检查打一张。
 *
 * 须以 `#/utils/print/service-apply-guidance-merge.config` 导入。
 */
export const GUIDANCE_EXAM_APPLY_MERGE_BY_PRESCRIPTION_NO = false;
