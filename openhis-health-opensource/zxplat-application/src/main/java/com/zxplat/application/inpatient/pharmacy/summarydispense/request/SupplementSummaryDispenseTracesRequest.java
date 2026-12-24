/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.summarydispense.request;

import com.zxplat.application.inpatient.pharmacy.summarydispense.dto.SummaryDispenseTraceLineSubmitDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 已发药汇总单补扫追溯码请求（IF-IPS-07）。
 *
 * <p>仅对 {@code SupplyDelivery.trace_no} 为空的供应行落码；已有码行跳过不覆盖。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "已发药汇总单补扫追溯码 IF-IPS-07", requiredProperties = {"summaryNo", "traceLines"})
public class SupplementSummaryDispenseTracesRequest {

    /** 汇总单号（与 IF-IPS-02 {@code summaryNo} / 发放行 {@code summary_no} 一致）。 */
    @Schema(description = "汇总单号")
    private String summaryNo;

    /**
     * 补扫行：{@code supplyRequestId} + 追溯码串。
     * 仅空码行生效；已扫行提交同码或异码均跳过。
     */
    @Schema(description = "补扫追溯码行（按供应行）")
    private List<SummaryDispenseTraceLineSubmitDto> traceLines;
}
