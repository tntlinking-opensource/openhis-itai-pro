/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.payment.response;

import com.zxplat.application.shared.payment.dto.RevisableSelfPayChannelRowDto;
import com.zxplat.framework.core.application.dto.OptionDto;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 可改自付渠道行 + 目标渠道下拉（已排除 SCAN_PAY）。
 */
@Getter
@Setter
public class ListRevisableSelfPayChannelsResponse {

    /** 支付主单主键。 */
    private Long paymentId;

    /**
     * 是否允许提交改渠道（主单 SUCCESS、未交账、无有效逆向且存在可改行）。
     */
    private Boolean reviseEnabled;

    /** 不可改时的说明（可改时为空）。 */
    private String reviseBlockedReason;

    /** 可改自付行（金额只读）。 */
    private List<RevisableSelfPayChannelRowDto> rows;

    /** 目标渠道下拉（用户可选可落库；不含 SCAN_PAY）。 */
    private List<OptionDto> payChannelOptions;
}
