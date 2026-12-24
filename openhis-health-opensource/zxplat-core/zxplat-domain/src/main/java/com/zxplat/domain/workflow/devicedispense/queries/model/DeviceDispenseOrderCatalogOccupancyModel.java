/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.devicedispense.queries.model;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 医嘱开立目录用：耗材发放预占行（候选库位 ∩ 目录耗材定义）。
 *
 * <p>供 {@code DeviceDispenseQueryService#listDeviceDispensesForOrderCatalogOccupancy} 返回；
 * 候选库房全局、不限就诊。草稿须未过 {@code limitTime}（约 2h）；待发一直占至执行或取消释放
 * （与药品「待发约 24h」不同，见 BR-DD-QRY-003）。</p>
 */
@Getter
@Setter
public class DeviceDispenseOrderCatalogOccupancyModel {

    /** 耗材定义主键（与目录行耗材 id 对齐）。 */
    private Long deviceDefId;

    /** 发放占用的库房库位。 */
    private Long locationId;

    /** 发放行声明数量（业务单位；目录预减须换算为拆零单位）。 */
    private BigDecimal quantity;

    /** 发放行数量单位编码。 */
    private String unitCode;

    /** 发放状态码（与 {@link com.zxplat.domain.share.enums.DispenseStatus#getCode()} 一致）。 */
    private String statusEnum;
}
