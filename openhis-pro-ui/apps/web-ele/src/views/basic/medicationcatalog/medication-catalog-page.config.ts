/**
 * 药品目录页院点可覆盖配置（产品默认）。
 *
 * <p>须以 {@code #/views/basic/medicationcatalog/medication-catalog-page.config} 导入，
 * 相对路径无法命中院点 override。院点可在
 * {@code projects/project-H\{code\}/overrides/.../medication-catalog-page.config.ts}
 * 打开民族药类型或叠加默认加价倍率。</p>
 */
export const medicationCatalogPageConfig = {
  /** 是否展示民族药类型筛选项、列与维护字段 */
  showEthnicMedicineType: false,
  /**
   * 是否展示一退两抗维护勾选与列表筛选项（产品默认开；国基院点 override 关）。
   */
  showOneRetreatTwoAntiFlag: true,
  /**
   * 新建药品时按分类预填的默认加价倍率（进货/期初同意读库字段）。
   * 未列出的分类不加价；院点 override 可追加西药/中成药等。
   */
  defaultMarkupRateByCategoryCode: {
    /** 中草药 */
    '4': 1.25,
  } as Record<string, number>,
};
