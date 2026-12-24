/**
 * 耗材目录编辑表单院点可覆盖配置（产品默认）。
 *
 * <p>须以 {@code #/views/basic/devicecatalog/device-catalog-form.config} 导入，
 * 相对路径无法命中院点 override。院点在
 * {@code projects/project-H\{code\}/overrides/…
 * 打开按医保码自动勾选高值。</p>
 */
export const deviceCatalogFormConfig = {
  /**
   * 按医保编码位数自动勾选「高值耗材」：仅 21 位为 true，其它位数取消。
   * 不强制医保编码/等级必填，也不做位数弹窗拦截。
   */
  autoMarkHvcmByYbNo: false,
};
