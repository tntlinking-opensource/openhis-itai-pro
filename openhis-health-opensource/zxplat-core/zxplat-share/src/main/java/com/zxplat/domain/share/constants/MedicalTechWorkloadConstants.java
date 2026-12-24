/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 医技工作量统计读侧语义码（AS-RPT-019；与 {@link NurseWorkloadConstants} 共享就诊域/主 Tab 口径）。
 */
public interface MedicalTechWorkloadConstants {

    /** 就诊范围：门诊。 */
    String ENCOUNTER_SCOPE_OUTPATIENT = NurseWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT;

    /** 就诊范围：住院。 */
    String ENCOUNTER_SCOPE_INPATIENT = NurseWorkloadConstants.ENCOUNTER_SCOPE_INPATIENT;

    /** 明细分页默认条数/页。 */
    int DEFAULT_PAGE_SIZE = NurseWorkloadConstants.DEFAULT_PAGE_SIZE;

    /** 主 Tab：诊疗执行。 */
    String MAIN_TAB_EXECUTION = NurseWorkloadConstants.MAIN_TAB_EXECUTION;

    /** 主 Tab：耗材使用。 */
    String MAIN_TAB_CONSUMABLE = NurseWorkloadConstants.MAIN_TAB_CONSUMABLE;

    /** 导出文件名前缀（AS-RPT-019 §7）。 */
    String EXPORT_FILE_NAME_PREFIX = "医技工作量";

    /** 就诊范围展示：门诊。 */
    String ENCOUNTER_SCOPE_OUTPATIENT_LABEL = NurseWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT_LABEL;

    /** 就诊范围展示：住院。 */
    String ENCOUNTER_SCOPE_INPATIENT_LABEL = NurseWorkloadConstants.ENCOUNTER_SCOPE_INPATIENT_LABEL;

    /** 高值耗材展示文案。 */
    String HVCM_HIGH_DISPLAY = NurseWorkloadConstants.HVCM_HIGH_DISPLAY;

    /** 低值耗材展示文案。 */
    String HVCM_LOW_DISPLAY = NurseWorkloadConstants.HVCM_LOW_DISPLAY;

    /** hvcm 未知展示兜底。 */
    String HVCM_UNKNOWN_DISPLAY = NurseWorkloadConstants.HVCM_UNKNOWN_DISPLAY;

    /**
     * ServiceRequest 执行科过滤：仅 TECH（医技工作量固定写入 prepare 前）。
     */
    String SR_ORG_CLASS_MODE_ONLY_TECH = NurseWorkloadConstants.SR_ORG_CLASS_MODE_ONLY_TECH;

    /**
     * 站卡「其他」桶伪科室主键：事实挂靠科无法回落到任一 TECH 站时入此桶，
     * 保证站卡处置/耗材/售价加总勾回页脚（禁止丢弃未归属行）。
     */
    Long UNASSIGNED_STATION_ORG_ID = -1L;

    /** 站卡「其他」桶展示名。 */
    String UNASSIGNED_STATION_ORG_NAME = "其他";
}