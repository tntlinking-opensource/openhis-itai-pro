/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.devicedispense.queries.model;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 耗材发放列表读模型。
 */
@Getter
@Setter
public class DeviceDispenseListModel {

    /** 主键。 */
    private Long id;

    /** 就诊主键。 */
    private Long encounterId;

    /** 状态枚举编码。 */
    private String statusEnum;

    /** 业务号。 */
    private String busNo;

    /** 设备申请主键。 */
    private Long deviceReqId;

    /**
     * 源发放主键（待退/已退对冲行指向原已发事实；正向行通常为空）。
     */
    private Long basedOnId;

    /** 批号（FIFO/拣配后实发批号；草稿可能为空）。 */
    private String lotNumber;

    /**
     * 本发放行数量（签发 FIFO 拆批后各行数量；护士站侧栏按行展示）。
     */
    private BigDecimal quantity;

    /** 发放人（已发放/部分发放）。 */
    private Long performerId;

    /** 配药人（已配药）。 */
    private Long preparerId;

    /** 发放时刻。 */
    private LocalDateTime dispenseTime;

    /** 配药时刻。 */
    private LocalDateTime prepareTime;
}
