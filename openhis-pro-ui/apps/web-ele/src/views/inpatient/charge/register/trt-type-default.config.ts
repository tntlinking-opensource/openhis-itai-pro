/**
 * 住院登记 / 门诊转住院：治疗类别默认值（医保 trt_type）。
 *
 * <p>产品主线不默认（空串，须手选或登记时再填）。
 * 院点经 `#/` override 为西医 {@code 1}。
 * 须以 {@code #/views/inpatient/charge/register/trt-type-default.config} 导入。</p>
 */
export const DEFAULT_TRT_TYPE_CODE = '';
