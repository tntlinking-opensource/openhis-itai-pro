/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.inoutdetail.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 住院患者入出明细报表人次页脚（IF-RPT-IOE-02）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院患者入出明细报表人次页脚")
public class InpatientInOutDetailFooterDto {

    /** 窗内入院人次（按 Encounter）。 */
    @Schema(description = "入院人次")
    private Long admissionPersonTimes;

    /** 窗内出院人次（按 Encounter）。 */
    @Schema(description = "出院人次")
    private Long dischargePersonTimes;

    /**
     * 当前筛选下全部明细行住院天数合计（与列表列同口径：即进不计出、业务出院日优先；忽略分页）。
     */
    @Schema(description = "住院总天数")
    private Long totalInpatientDays;
}
