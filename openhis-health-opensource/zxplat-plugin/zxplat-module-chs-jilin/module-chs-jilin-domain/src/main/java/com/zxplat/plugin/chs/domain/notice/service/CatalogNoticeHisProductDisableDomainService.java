/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.plugin.chs.domain.notice.model.DisableHisProductsResult;
import com.zxplat.plugin.chs.domain.notice.port.CatalogNoticeHisProductPort;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 待办关联：按院内 busNo 批量停用基础目录（诊疗/药品/耗材）。
 */
@Service
@RequiredArgsConstructor
public class CatalogNoticeHisProductDisableDomainService {

    private static final int MAX_BUS_NOS = 500;

    private final CatalogNoticeHisProductPort hisProductPort;

    @Transactional
    public DisableHisProductsResult disableByBusNos(List<String> busNos, Long operatorId) {
        Set<String> normalized = new LinkedHashSet<>();
        if (busNos != null) {
            for (String busNo : busNos) {
                String b = trimToNull(busNo);
                if (b != null) {
                    normalized.add(b);
                }
            }
        }
        if (normalized.isEmpty()) {
            throw new BusinessException(ChsErrorCodes.NOTICE_PARAM_INVALID, "busNos 不能为空");
        }
        if (normalized.size() > MAX_BUS_NOS) {
            throw new BusinessException(
                ChsErrorCodes.NOTICE_PARAM_INVALID,
                "单次最多停用 " + MAX_BUS_NOS + " 个院内编码");
        }
        return hisProductPort.disableActiveProductsByBusNos(new ArrayList<>(normalized), operatorId);
    }
}