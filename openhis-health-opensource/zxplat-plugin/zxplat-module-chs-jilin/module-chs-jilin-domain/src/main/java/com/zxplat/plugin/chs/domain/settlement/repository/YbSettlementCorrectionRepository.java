/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.settlement.repository;

import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementCorrection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/** {@link YbSettlementCorrection} 仓储 */
public interface YbSettlementCorrectionRepository extends JpaRepository<YbSettlementCorrection, Long> {

    /**
     * 按结算回执查询冲正记录，按冲正时间倒序。
     *
     * @param settlementRecordId 结算回执主键
     * @param tenantId           租户 ID
     */
    List<YbSettlementCorrection> findAllBySettlementRecordIdAndTenantIdAndIsDeletedFalseOrderByCorrectedAtDesc(
        Long settlementRecordId, Long tenantId);

    /**
     * 按原报文 ID 批量查冲正审计（用于清单页标记已冲正）。
     *
     * @param omsgids  原发送方报文 ID 集合
     * @param tenantId 租户 ID
     */
    List<YbSettlementCorrection> findAllByOmsgidInAndTenantIdAndIsDeletedFalse(
        Collection<String> omsgids, Long tenantId);

    /**
     * 是否已对某原报文做过 2601 冲正审计。
     *
     * @param omsgid   原发送方报文 ID
     * @param tenantId 租户 ID
     */
    boolean existsByOmsgidAndTenantIdAndIsDeletedFalse(String omsgid, Long tenantId);
}
