/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.inpatient.command;

import lombok.Data;
import lombok.experimental.Accessors;

/** 2304 正式结算命令 */
@Data
@Accessors(chain = true)
public class IpConfirmSettleCommand {

    /** 收银草稿 id。 */
    private Long paymentDraftId;
    /** 预结算快照 id。 */
    private Long preSettleId;
    /** 就诊 id。 */
    private Long encounterId;
    /** 操作员执业者 id。 */
    private Long operatorId;
    /** 租户 id。 */
    private Long tenantId;
    /** 确认前刷新的就诊凭证类型；空则沿用预结算快照。 */
    private String mdtrtCertType;
    /** 确认前刷新的就诊凭证号/卡密；空则沿用预结算快照。 */
    private String mdtrtCertNo;
}
