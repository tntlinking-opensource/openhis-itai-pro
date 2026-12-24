/**
 * 住院登记「补录/二次编辑」时，人口学与住址字段是否强制必填（星号 + 保存校验）。
 *
 * <p>产品主线 {@code false}：首次登记与补录均不强制国籍/民族/籍贯/出生地/婚姻/职业/住址等。
 * 国基等院点经 `#/` override 为 {@code true}：仅二次编辑补录时必填。
 * 须以 {@code #/views/inpatient/charge/register/profile-edit-demographic-required.config} 导入。</p>
 */
export const PROFILE_EDIT_DEMOGRAPHIC_REQUIRED = false;
