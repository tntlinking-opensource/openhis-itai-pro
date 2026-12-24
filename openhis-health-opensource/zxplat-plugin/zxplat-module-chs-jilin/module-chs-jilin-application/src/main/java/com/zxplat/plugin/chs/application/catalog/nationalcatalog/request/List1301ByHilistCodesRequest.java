/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.catalog.nationalcatalog.request;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

/**
 * 按医保码批量拉 1301 明细（选码展开）。
 */
@Data
@Accessors(chain = true)
public class List1301ByHilistCodesRequest {

    private String contractBusNo;

    private Long contractId;

    /** 目录类型，缺省 101 */
    private String listType;

    private List<String> hilistCodes = new ArrayList<>();

    private String valiFlag;

    private Boolean excludePlatformExpired;
}
