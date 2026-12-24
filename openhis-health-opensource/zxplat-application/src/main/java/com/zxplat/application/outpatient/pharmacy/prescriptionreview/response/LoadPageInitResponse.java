/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.pharmacy.prescriptionreview.response;

import com.zxplat.framework.core.application.dto.OptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 点评记录页初始化响应（IF-PRV-01）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "点评记录页初始化响应")
public class LoadPageInitResponse {

    /** 点评状态下拉（PENDING / REVIEWED）。 */
    @Schema(description = "点评状态下拉")
    private List<OptionDto> statusOptions;

    /** 是否合理下拉（合理 / 不合理）。 */
    @Schema(description = "是否合理下拉")
    private List<OptionDto> reasonableOptions;

    /**
     * 重点药类型下拉（基药 / 国家重点监控 / 集采 / 抗生素）。
     *
     * <p>value = {@code KeyDrugType} code（BASIC/NATIONAL_MONITOR/CENTRAL_PURCHASE/ANTIBIOTIC/ONE_RETREAT_TWO_ANTI）。</p>
     */
    @Schema(description = "重点药类型下拉")
    private List<OptionDto> keyDrugTypeOptions;

    /**
     * 被点评处方类别下拉（术语 355 {@code rx_type_code}）。
     *
     * <p>已排除急诊/儿科轨及历史饮片冗余码 {@code 9}；与门诊处方查看同口径。</p>
     */
    @Schema(description = "处方类别下拉（被点评处方类型）")
    private List<OptionDto> rxTypeOptions;

    /** 默认点评日起（yyyy-MM-dd，本月首日）。 */
    @Schema(description = "默认点评日起")
    private String defaultReviewedDateFrom;

    /** 默认点评日止（yyyy-MM-dd，本月末日）。 */
    @Schema(description = "默认点评日止")
    private String defaultReviewedDateTo;
}
