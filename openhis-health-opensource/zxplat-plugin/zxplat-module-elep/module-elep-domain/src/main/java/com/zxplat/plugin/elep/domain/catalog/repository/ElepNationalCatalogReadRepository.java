/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.catalog.repository;

import com.zxplat.plugin.elep.domain.catalog.model.ElepNationalCatalogRow;

import java.util.List;
import java.util.Optional;

/** 只读访问 {@code yb_national_catalog_item}（不依赖 module-chs-jilin-application）。 */
public interface ElepNationalCatalogReadRepository {

    long resolveCatalogEpochMillis(Long contractId, Long tenantId);

    long countRows(Long contractId, Long tenantId);

    List<ElepNationalCatalogRow> pageDistinctDrug(
            Long contractId,
            Long tenantId,
            String keyword,
            String hilistCodeExact,
            String prodentpName,
            int limit,
            int offset);

    long countDistinctDrug(
            Long contractId,
            Long tenantId,
            String keyword,
            String hilistCodeExact,
            String prodentpName);

    List<ElepNationalCatalogRow> page1301DetailDrug(
            Long contractId,
            Long tenantId,
            String keyword,
            String hilistCodeExact,
            String aprvno,
            String spec,
            String prodentpName,
            int limit,
            int offset);

    long count1301DetailDrug(
            Long contractId,
            Long tenantId,
            String keyword,
            String hilistCodeExact,
            String aprvno,
            String spec,
            String prodentpName);

    List<ElepNationalCatalogRow> pageDiagnosis(
            Long contractId,
            Long tenantId,
            String keyword,
            String hilistCodeExact,
            int limit,
            int offset);

    long countDiagnosis(Long contractId, Long tenantId, String keyword, String hilistCodeExact);

    Optional<ElepNationalCatalogRow> findDrugByCode(
            Long contractId,
            Long tenantId,
            String hilistCode,
            String aprvno,
            String spec);

    /**
     * 目录镜像中是否存在该编码的中药饮片（list_type=102）。
     *
     * @param tenantId   租户
     * @param hilistCode 医保目录编码
     * @return 存在饮片目录行为 true
     */
    boolean existsHerbDrugByCode(Long tenantId, String hilistCode);

    Optional<ElepNationalCatalogRow> findDiagnosisByCode(
            Long contractId,
            Long tenantId,
            String hilistCode);
}
