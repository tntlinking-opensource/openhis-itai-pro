/**
 * 病案首页「医保业务」上传入口开关（4401 / 4402 / 4701）。
 *
 * 主线默认打开；院点如需关闭可在
 * `projects/project-H{定点}/overrides/views/mrms/homepage/homepage-ins-upload.config.ts` override。
 *
 * 须以 `#/views/mrms/homepage/homepage-ins-upload.config` 导入，相对路径不走院点 override。
 *
 * 4401/4402/4701 后端另有院点 yml 门禁（真调/拒绝）；本文件只控前端入口显隐。
 */

/** 【4401】住院病案首页信息上传 */
export const MRMS_HOMEPAGE_4401_UPLOAD_ENABLED = true;

/** 【4402】住院医嘱记录上传 */
export const MRMS_HOMEPAGE_4402_ORDER_UPLOAD_ENABLED = true;

/** 【4701】电子病历上传 */
export const MRMS_HOMEPAGE_4701_EMR_UPLOAD_ENABLED = true;
