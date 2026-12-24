/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.account.repository;

import com.zxplat.domain.administration.account.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 就诊账户仓储：按就诊与类型定位账户，支撑计费入账与默认账户解析。
 */
public interface AccountRepository extends JpaRepository<Account, Long>, JpaSpecificationExecutor<Account> {
    /**
     * 按主键加载账户。
     *
     * @param id 账户主键
     * @return 存在时的账户
     */
    Optional<Account> findById(Long id);

    /**
     * 列出某就诊下的全部账户（多类型并存场景）。
     *
     * @param encounterId 就诊主键
     * @return 账户列表
     */
    List<Account> findAllByEncounterId(Long encounterId);

    /**
     * 解析就诊下某类型的默认账户（用于自动扣费入口）。
     *
     * @param encounterId 就诊主键
     * @param typeCode    账户类型编码
     * @return 默认账户或空
     */
    Optional<Account> findFirstByEncounterIdAndTypeCodeAndDefaultFlagTrue(Long encounterId, String typeCode);

    /**
     * 解析就诊下某类型的默认且有效账户（{@code status_enum} 须为有效态 code）。
     *
     * @param encounterId 就诊主键
     * @param typeCode    账户类型编码
     * @param statusEnum  主状态 code（如 {@link com.zxplat.domain.share.enums.PublicationStatus#ACTIVE}）
     * @return 默认有效账户或空
     */
    Optional<Account> findFirstByEncounterIdAndTypeCodeAndDefaultFlagTrueAndStatusEnum(
        Long encounterId, String typeCode, String statusEnum);

    /**
     * 按患者、就诊与类型唯一定位账户（常用于幂等创建前探测）。
     *
     * @param patientId   患者主键
     * @param encounterId 就诊主键
     * @param typeCode    账户类型编码
     * @return 匹配账户或空
     */
    Optional<Account> findFirstByPatientIdAndEncounterIdAndTypeCode(Long patientId, Long encounterId, String typeCode);

    /**
     * 列出某就诊下指定主状态的有效账户行。
     *
     * @param encounterId 就诊主键
     * @param statusEnum  主状态 code
     * @return 账户列表
     */
    List<Account> findAllByEncounterIdAndStatusEnum(Long encounterId, String statusEnum);

    /**
     * 按就诊主键集合与账户类型批量加载账户（预交金在院队列余额组装，避免 N+1）。
     *
     * @param encounterIds 就诊主键集合
     * @param typeCode     账户类型编码
     * @return 匹配账户列表
     */
    List<Account> findByEncounterIdInAndTypeCode(Collection<Long> encounterIds, String typeCode);

    /**
     * 按费用性质合同业务号列出账户行（报表按 fin_contract.bus_no 反查就诊候选）。
     *
     * @param contractNo {@code fin_contract.bus_no}；调用方须已 trim
     * @return 匹配账户列表（可含停用/软删，调用方过滤）
     */
    List<Account> findAllByContractNo(String contractNo);

    /**
     * 按险种码批量列出账户（报表职工/居民筛选反查就诊）。
     *
     * @param insutypes 平台 {@code insutype} 码集合
     * @return 匹配账户列表（可含停用/软删，调用方过滤）
     */
    List<Account> findByInsutypeIn(Collection<String> insutypes);
}
