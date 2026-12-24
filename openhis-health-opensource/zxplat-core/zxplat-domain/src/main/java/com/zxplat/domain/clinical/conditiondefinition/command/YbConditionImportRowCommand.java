/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.clinical.conditiondefinition.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 医保诊断目录导入行（写入指定 sourceEnum）。
 */
@Getter
@Setter
public class YbConditionImportRowCommand {
    private String conditionCode;
    private String name;
    private String pyStr;
    /**
     * 医保码；可空则落库时用 {@link #conditionCode}。
     * <p>可选词拆行时：主名行与派生行共用原 hilist 码，派生行 conditionCode 为 {@code 原码#短名}。</p>
     */
    private String ybNo;
}
