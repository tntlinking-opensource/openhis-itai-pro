/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.catalog.invoker;

import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.plugin.chs.bridge.catalog.mapper.CatalogPlatformMapper;
import com.zxplat.plugin.chs.bridge.catalog.support.CatalogPlatformSupport;
import com.zxplat.plugin.chs.domain.share.constants.ChsCatalogConstants;
import com.zxplat.plugin.chs.domain.catalog.access.ChsInsuranceContractReader;
import com.zxplat.plugin.chs.domain.catalog.command.Refresh1312Command;
import com.zxplat.plugin.chs.domain.catalog.command.UpsertNationalCatalogRowCommand;
import com.zxplat.plugin.chs.domain.catalog.result.Refresh1312Result;
import com.zxplat.plugin.chs.domain.catalog.service.YbNationalCatalogDomainService;
import com.zxplat.plugin.chs.domain.catalog.service.YbNationalCatalogQueryService;
import com.zxplat.plugin.chs.domain.contract.ChsContractSnapshot;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.gateway.client.InsuranceGatewayClient;
import com.zxplat.plugin.chs.gateway.client.ResultBody;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.gateway.scheme.catalog.assembler.Catalog1312InputAssembler;
import com.zxplat.plugin.chs.gateway.scheme.catalog.model.Cat1312Input;
import com.zxplat.plugin.chs.gateway.scheme.catalog.parser.Cat1312OutputParser;
import com.zxplat.plugin.chs.domain.share.constants.ChsPlatformCodes;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** 【1312】国家目录分页拉取出站（gateway invoke → domain upsert → 回传本页行）。 */
@Component
@RequiredArgsConstructor
public class Cat1312Invoker implements com.zxplat.plugin.chs.domain.catalog.access.Cat1312Invoker {

    private final InsuranceGatewayClient gatewayClient;
    private final Catalog1312InputAssembler catalog1312InputAssembler;
    private final YbNationalCatalogDomainService catalogDomainService;
    private final YbNationalCatalogQueryService catalogQueryService;
    private final CatalogPlatformMapper catalogPlatformMapper;
    private final ChsInsuranceContractReader contractReader;
    private final CatalogPlatformSupport catalogPlatformSupport;

    @Override
    public Refresh1312Result invoke(Refresh1312Command command) {
        ChsContractSnapshot contract = contractReader.requireContract(
            command.getContractBusNo(), command.getContractId());
        String contractBusNo = contractReader.requireContractBusNo(contract);
        Long contractId = contract.id();
        Long operatorId = catalogPlatformSupport.requireOperatorId("请先登录后再刷新医保目录");
        String insuAdmdvs = catalogPlatformSupport.requireAdmVs(contractBusNo);

        int pageNum = command.getPlatformPageNum() != null ? command.getPlatformPageNum() : 1;
        int pageSize = command.getPlatformPageSize() != null
            ? command.getPlatformPageSize()
            : ChsCatalogConstants.DEFAULT_PLATFORM_PAGE_SIZE;

        Cat1312Input input = catalog1312InputAssembler.assemble(
            insuAdmdvs,
            command,
            resolveUpdtTime(contractId, command.getUpdtTime()),
            pageNum,
            pageSize);

        ResultBody body = gatewayClient.invoke(
            contractBusNo,
            ChsInfNo.CATALOG_QUERY,
            input,
            catalogPlatformSupport.buildInvokeContext(operatorId));

        assertPlatformSuccess(body);
        List<UpsertNationalCatalogRowCommand> rows =
            catalogPlatformMapper.toUpsertCommands(Cat1312OutputParser.parseRows(body));
        if (rows.isEmpty()) {
            return Refresh1312Result.empty(pageNum, pageSize);
        }
        int upsertCount = catalogDomainService.upsertRows(
            contractId,
            TenantUtils.getCurrentTenantId(),
            operatorId,
            rows);
        return new Refresh1312Result()
            .setUpsertCount(upsertCount)
            .setRows(rows)
            .setPlatformPageNum(pageNum)
            .setPlatformPageSize(pageSize);
    }

    private String resolveUpdtTime(Long contractId, String requestUpdtTime) {
        if (isNotEmpty(requestUpdtTime)) {
            return requestUpdtTime.trim();
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        return catalogQueryService.findMaxUpdtTime(contractId, tenantId)
            .map(ChsCatalogConstants.UPDT_TIME_DATE_FORMATTER::format)
            .orElse(ChsCatalogConstants.DEFAULT_CATALOG_UPDT_TIME);
    }

    private static void assertPlatformSuccess(ResultBody body) {
        if (body == null || !ChsPlatformCodes.INFCODE_SUCCESS.equals(body.getInfcode())) {
            String msg = "empty response";
            if (body != null && body.getErrMsg() != null) {
                msg = body.getErrMsg();
            }
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "1312 平台失败: " + msg);
        }
    }
}