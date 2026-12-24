/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.catalog.nationalcatalog.service;

import com.zxplat.plugin.chs.application.catalog.nationalcatalog.mapper.InsuranceNationalCatalogMapper;
import com.zxplat.plugin.chs.application.catalog.nationalcatalog.request.List1301ByHilistCodesRequest;
import com.zxplat.plugin.chs.application.catalog.nationalcatalog.request.QueryNationalCatalogRequest;
import com.zxplat.plugin.chs.application.catalog.nationalcatalog.response.Refresh1312Response;
import com.zxplat.plugin.chs.domain.catalog.access.Cat1312Invoker;
import com.zxplat.plugin.chs.domain.catalog.access.ChsInsuranceContractReader;
import com.zxplat.plugin.chs.domain.catalog.command.Refresh1312Command;
import com.zxplat.plugin.chs.domain.catalog.entity.YbNationalCatalogItem;
import com.zxplat.plugin.chs.domain.catalog.queries.NationalCatalogPageQuery;
import com.zxplat.plugin.chs.domain.catalog.repository.YbNationalCatalogItemLookup;
import com.zxplat.plugin.chs.domain.catalog.result.NationalCatalogItemResult;
import com.zxplat.plugin.chs.domain.catalog.result.Refresh1312Result;
import com.zxplat.plugin.chs.domain.catalog.service.YbNationalCatalogQueryService;
import com.zxplat.plugin.chs.domain.catalog.support.NationalCatalogPickerDisplayEnricher;
import com.zxplat.plugin.chs.domain.contract.ChsContractSnapshot;
import com.zxplat.plugin.chs.domain.notice.queryservice.NationalCatalogOverlayQueryService;
import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 国家目录管理页 UI 应用服务（POST /api/app/insuranceNationalCatalog/*）。
 * <p>职责：本地镜像分页查询（合成局文 overlay 选码可用）、1312 实时刷新、按码批量展开 1301。</p>
 */
@Service
@RequiredArgsConstructor
public class InsuranceNationalCatalogAppService {

    private final YbNationalCatalogQueryService nationalCatalogQueryService;
    private final NationalCatalogOverlayQueryService overlayQueryService;
    private final NationalCatalogPickerDisplayEnricher pickerDisplayEnricher;
    private final ChsInsuranceContractReader contractReader;
    private final Cat1312Invoker cat1312Invoker;
    private final YbNationalCatalogItemLookup catalogItemLookup;

    /**
     * 分页查询本地国家医保目录镜像（镜像 ⋈ 同码补齐 ⋈ overlay）。
     */
    public PagedResult<NationalCatalogItemResult> queryNationalCatalogPage(QueryNationalCatalogRequest request) {
        QueryNationalCatalogRequest safe = request == null ? new QueryNationalCatalogRequest() : request;
        ChsContractSnapshot contract = contractReader.requireContract(safe.getContractBusNo(), safe.getContractId());
        Long tenantId = TenantUtils.getCurrentTenantId();
        NationalCatalogPageQuery query = InsuranceNationalCatalogMapper.toPageQuery(
            safe, contract.id(), tenantId);
        var page = nationalCatalogQueryService.page(query);
        List<NationalCatalogItemResult> rows = new ArrayList<>(page.getContent().size());
        for (YbNationalCatalogItem item : page.getContent()) {
            rows.add(InsuranceNationalCatalogMapper.toItemResult(item));
        }
        // 1312 摘要补包装拆零；1305 明细补甲乙类（局文 overlay 仍可覆盖）
        pickerDisplayEnricher.enrichMissingDisplayFields(contract.id(), tenantId, rows);
        overlayQueryService.decorateSelectable(
            tenantId, contract.id(), safe.getListType(), rows, LocalDate.now());
        return PagedResult.of(rows, page.getTotalElements(), query.springPageIndex() + 1, query.getBoundedPageSize());
    }

    /**
     * 调用 1312 接口实时刷新国家目录并 upsert 至本地镜像。
     *
     * @return upsert 行数 + 本页平台行（供 UI 直出确认，无需再查本地镜像）
     */
    public Refresh1312Response refreshFromPlatform1312(Refresh1312Command request) {
        Refresh1312Command safe = request == null ? new Refresh1312Command() : request;
        Refresh1312Result result = cat1312Invoker.invoke(safe);
        List<NationalCatalogItemResult> items =
            InsuranceNationalCatalogMapper.toItemResults(result.getRows());
        boolean hasMore = items.size() >= Math.max(result.getPlatformPageSize(), 1);
        return new Refresh1312Response()
            .setUpsertCount(result.getUpsertCount())
            .setItems(items)
            .setPlatformPageNum(result.getPlatformPageNum())
            .setPlatformPageSize(result.getPlatformPageSize())
            .setHasMore(hasMore);
    }

    /**
     * 按医保码批量拉 1301 明细（选码展开；不去重）。
     */
    public List<NationalCatalogItemResult> list1301DetailsByHilistCodes(List1301ByHilistCodesRequest request) {
        List1301ByHilistCodesRequest safe =
            request == null ? new List1301ByHilistCodesRequest() : request;
        ChsContractSnapshot contract = contractReader.requireContract(safe.getContractBusNo(), safe.getContractId());
        Long tenantId = TenantUtils.getCurrentTenantId();
        Set<String> codes = new LinkedHashSet<>();
        if (safe.getHilistCodes() != null) {
            for (String code : safe.getHilistCodes()) {
                if (StringUtils.hasText(code)) {
                    codes.add(code.trim());
                }
            }
        }
        if (codes.isEmpty()) {
            return List.of();
        }
        String listType = StringUtils.hasText(safe.getListType()) ? safe.getListType().trim() : "101";
        String valiFlag = StringUtils.hasText(safe.getValiFlag()) ? safe.getValiFlag().trim() : "1";
        boolean excludeExpired = !Boolean.FALSE.equals(safe.getExcludePlatformExpired());
        List<YbNationalCatalogItem> items = catalogItemLookup.list1301ByHilistCodes(
            contract.id(),
            tenantId,
            listType,
            codes,
            valiFlag,
            excludeExpired);
        List<NationalCatalogItemResult> rows = new ArrayList<>(items.size());
        for (YbNationalCatalogItem item : items) {
            rows.add(InsuranceNationalCatalogMapper.toItemResult(item));
        }
        overlayQueryService.decorateSelectable(
            tenantId, contract.id(), listType, rows, LocalDate.now());
        return rows;
    }
}
