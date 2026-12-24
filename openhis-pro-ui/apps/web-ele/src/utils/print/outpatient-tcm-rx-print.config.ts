/**
 * 门诊中药处方打印饮片重量口径。
 *
 * 产品/院点默认 false：tcmHerbRows 用发放总量（slip.quantity）。
 * 院点 override 为 true：用每付重量（slip.doseValue）。
 *
 * 须以 `#/utils/print/outpatient-tcm-rx-print.config` 导入。
 */
export const TCM_RX_PRINT_HERB_WEIGHT_PER_DOSE = false;

/**
 * 同方内 FIFO 拆批：相同饮片（同 medReq / medication）是否合并数量后再入 tcmHerbRows。
 * 产品/院点默认 false（按发放行原样打）；院点 override 为 true。
 */
export const TCM_RX_PRINT_MERGE_SAME_HERB_LOTS = false;
