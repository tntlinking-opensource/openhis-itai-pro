/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.summarydispense.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 已发药汇总单补扫追溯码响应（IF-IPS-07）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "已发药汇总单补扫追溯码响应")
public class SupplementSummaryDispenseTracesResponse {

    /** 本轮实际补扫（空→有）的供应行条数。 */
    @Schema(description = "本轮补扫成功行数")
    private Integer assignedLineCount;

    /** 提交中因已有码被跳过的行数。 */
    @Schema(description = "已扫跳过行数")
    private Integer skippedAlreadyAssignedCount;

    /** 成功提示文案。 */
    @Schema(description = "成功提示")
    private String message;
}
