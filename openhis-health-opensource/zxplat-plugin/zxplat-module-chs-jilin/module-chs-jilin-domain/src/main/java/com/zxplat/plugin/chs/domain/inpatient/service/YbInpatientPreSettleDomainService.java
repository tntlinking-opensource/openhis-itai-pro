/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.inpatient.service;


import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.domain.settlement.model.PlatformSetlinfoFields;
import com.zxplat.plugin.chs.domain.share.enums.MidSetlFlag;
import com.zxplat.plugin.chs.domain.inpatient.command.IpConfirmSettleCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleContext;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientPreSettle;
import com.zxplat.plugin.chs.domain.inpatient.repository.YbInpatientPreSettleRepository;
import com.zxplat.plugin.chs.domain.settlement.service.ChargeBatchLifecycle;
import com.zxplat.plugin.chs.domain.settlement.support.SetlinfoFieldSupport;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** 住院预结算快{@code yb_inpatient_pre_settle} 持久化 */
@Service
@RequiredArgsConstructor
public class YbInpatientPreSettleDomainService {

    private final YbInpatientPreSettleRepository inpatientPreSettleRepository;
    private final ChargeBatchLifecycle chargeBatchLifecycle;

    /**
     * 将 2303 预结算结果写入 {@code yb_inpatient_pre_settle} 并置为 ACTIVE。
     *
     * @param context           住院结算编排上下文
     * @param mdtrtId           平台就诊 ID
     * @param setlinfo          2303 输出 setlinfo 金额字段
     * @param chargeItemIdsJson 本批次收费项 ID 列表 JSON
     * @param tenantId          租户 ID
     * @return 持久化后的预结算快照
     */
    public YbInpatientPreSettle saveActiveFrom2303(
        IpSettleContext context,
        String mdtrtId,
        PlatformSetlinfoFields setlinfo,
        String chargeItemIdsJson,
        Long tenantId) {
        YbInpatientPreSettle row = new YbInpatientPreSettle();
        row.setPaymentDraftId(context.getPaymentDraftId());
        row.setEncounterId(context.getEncounterId());
        row.setContractId(context.getContractId());
        row.setContractBusNo(context.getContractBusNo());
        row.setMdtrtId(mdtrtId);
        row.setPsnNo(context.getPsnNo());
        row.setInsuplcAdmdvs(context.getInsuplcAdmdvs());
        row.setMdtrtCertType(context.getMdtrtCertType());
        row.setMdtrtCertNo(context.getMdtrtCertNo());
        row.setInsutype(context.getInsutype());
        row.setAcctUsedFlag(context.getAcctUsedFlag());
        row.setPsnSetlway(context.getPsnSetlway());
        row.setMedType(context.getMedType());
        row.setSettleMode(context.getSettleMode());
        // 与平台入参一致：mid_setl_flag 恒为 0（本地 MID_SETTLE 仅跳过 2402，不表示平台中途）。
        row.setMidSetlFlag(MidSetlFlag.NO.getCode());
        SetlinfoFieldSupport.applyInpatientPreSettleAmountFields(row, setlinfo);
        // Pre：零售/上传分差来自 ContextLoader（平台 medfee 写入后仍保留上传口径）
        SetlinfoFieldSupport.applyInpatientRetailUploadDiff(
            row,
            context.getRetailMedfeeSumamt(),
            context.getUploadMedfeeSumamt(),
            context.getRetailUploadDiffAmt());
        row.setChargeItemIds(chargeItemIdsJson);
        row.setStatus(YbInpatientPreSettle.STATUS_ACTIVE);
        row.setTenantId(tenantId);
        row.setCreatedAt(LocalDateTime.now());
        return inpatientPreSettleRepository.save(row);
    }

    /**
     * 按 preSettleId 或 paymentDraftId 定位 ACTIVE 预结算快照（2304 确认结算前置）。
     *
     * @param command  正式结算命令
     * @param tenantId 租户 ID
     * @return 匹配的预结算快照
     */
    public YbInpatientPreSettle requireForConfirm(IpConfirmSettleCommand command, Long tenantId) {
        if (command.getPreSettleId() != null) {
            return inpatientPreSettleRepository.findFirstByIdAndTenantIdAndIsDeletedFalse(
                command.getPreSettleId(), tenantId)
                .orElseThrow(() -> new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "未找到预结算快照"));
        }
        if (command.getPaymentDraftId() != null) {
            return inpatientPreSettleRepository
                .findFirstByPaymentDraftIdAndStatusAndTenantIdAndIsDeletedFalseOrderByCreatedAtDesc(
                    command.getPaymentDraftId(), YbInpatientPreSettle.STATUS_ACTIVE, tenantId)
                .orElseThrow(() -> new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "未找到预结算快照"));
        }
        throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "缺少 preSettleId paymentDraftId");
    }

    /**
     * 将预结算快照标记为已结算并持久化。
     *
     * @param pre 预结算快照
     */
    public void markSettledAndSave(YbInpatientPreSettle pre) {
        chargeBatchLifecycle.markInpatientPreSettleSettled(pre);
        inpatientPreSettleRepository.save(pre);
    }

    /**
     * 将预结算快照标记为已撤销并持久化。
     *
     * @param pre 预结算快照
     */
    public void markRevokedAndSave(YbInpatientPreSettle pre) {
        chargeBatchLifecycle.markInpatientPreSettleRevoked(pre);
        inpatientPreSettleRepository.save(pre);
    }

    /**
     * 将预结算快照标记为已取消并持久化。
     *
     * @param pre 预结算快照
     */
    public void markCancelledAndSave(YbInpatientPreSettle pre) {
        chargeBatchLifecycle.markInpatientPreSettleCancelled(pre);
        inpatientPreSettleRepository.save(pre);
    }

    /**
     * 取消指定支付草稿下所有 ACTIVE 预结算快照。
     *
     * @param paymentDraftId 支付草稿 ID
     * @param tenantId       租户 ID
     */
    public void cancelActivePreSettlesForDraft(Long paymentDraftId, Long tenantId) {
        // Gate：无草稿则无需取消
        if (paymentDraftId == null) {
            return;
        }
        List<YbInpatientPreSettle> activeRows = inpatientPreSettleRepository
            .findAllByPaymentDraftIdAndStatusAndTenantIdAndIsDeletedFalseOrderByCreatedAtAsc(
                paymentDraftId, YbInpatientPreSettle.STATUS_ACTIVE, tenantId);
        // Cmd：逐条标 CANCELLED，避免同草稿叠 ACTIVE
        for (YbInpatientPreSettle row : activeRows) {
            markCancelledAndSave(row);
        }
    }

    /**
     * 取消指定就诊下所有 ACTIVE 预结算快照（跨支付草稿）。
     *
     * <p>住院费用时刻在变：再次预结算前须作废同就诊历史试算，保证后续读到的 ACTIVE
     * 仅为本轮 2303 结果，禁止叠多条 ACTIVE 导致现金/统筹展示串单。</p>
     *
     * @param encounterId 就诊主键
     * @param tenantId    租户 ID
     */
    public void cancelActivePreSettlesForEncounter(Long encounterId, Long tenantId) {
        // Gate：缺就诊或租户则无法定位
        if (encounterId == null || tenantId == null) {
            return;
        }
        List<YbInpatientPreSettle> activeRows = inpatientPreSettleRepository
            .findAllByEncounterIdAndStatusAndTenantIdAndIsDeletedFalseOrderByCreatedAtAsc(
                encounterId, YbInpatientPreSettle.STATUS_ACTIVE, tenantId);
        // Cmd：同就诊历史 ACTIVE 一律取消
        for (YbInpatientPreSettle row : activeRows) {
            markCancelledAndSave(row);
        }
    }

    /**
     * 换新平台就诊后，用 2303 结果刷新仍为 ACTIVE 的预结算快照（保留 paymentDraftId / chargeItemIds）。
     *
     * @param row      ACTIVE 预结算行
     * @param mdtrtId  新平台就诊 ID
     * @param setlinfo 2303 setlinfo
     * @return 持久化后的快照
     */
    public YbInpatientPreSettle refreshActiveFrom2303(
            YbInpatientPreSettle row,
            String mdtrtId,
            PlatformSetlinfoFields setlinfo) {
        if (row == null) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "预结算快照不存在");
        }
        if (!YbInpatientPreSettle.STATUS_ACTIVE.equals(row.getStatus())) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "预结算快照状态非法，无法刷新");
        }
        row.setMdtrtId(mdtrtId);
        SetlinfoFieldSupport.applyInpatientPreSettleAmountFields(row, setlinfo);
        return inpatientPreSettleRepository.save(row);
    }

    /**
     * 刷新 ACTIVE 预结算快照上的就诊凭证（卡密短时效场景）。
     *
     * <p>2303 成功后前端重读卡密，确认 2304 前写入快照，避免沿用预结时已过期的旧串。</p>
     *
     * @param row           ACTIVE 预结算行
     * @param mdtrtCertType 就诊凭证类型；空则不改类型
     * @param mdtrtCertNo   就诊凭证号/卡密；必填
     * @return 持久化后的快照
     */
    public YbInpatientPreSettle refreshCredentialAndSave(
        YbInpatientPreSettle row,
        String mdtrtCertType,
        String mdtrtCertNo) {
        // Gate：无行 / 非 ACTIVE / 空卡密 → 拒绝覆盖
        if (row == null) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "预结算快照不存在");
        }
        if (!YbInpatientPreSettle.STATUS_ACTIVE.equals(row.getStatus())) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "预结算快照状态非法，无法刷新就诊凭证");
        }
        if (mdtrtCertNo == null || mdtrtCertNo.isBlank()) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "就诊凭证号为空，无法刷新");
        }
        // Cmd：覆盖快照凭证（类型可空保留原值）；供后续 2304 组包
        String trimmedNo = mdtrtCertNo.trim();
        if (mdtrtCertType != null && !mdtrtCertType.isBlank()) {
            row.setMdtrtCertType(mdtrtCertType.trim());
        }
        row.setMdtrtCertNo(trimmedNo);
        return inpatientPreSettleRepository.save(row);
    }

    /**
     * 仅对齐 ACTIVE 预结算快照上的平台就诊号（金额不变）。
     *
     * <p>用于确认结算前：本地 map/费用上传已是新号，但快照仍记死就诊换号前旧号时的纠偏，
     * 避免 2404 把本单现行在院号当「多余在院」误销。</p>
     *
     * @param row     ACTIVE 预结算行
     * @param mdtrtId 应保留的平台就诊 ID（与当前 map/费用上传一致）
     * @return 持久化后的快照
     */
    public YbInpatientPreSettle alignMdtrtIdAndSave(YbInpatientPreSettle row, String mdtrtId) {
        // Gate：无行无法对齐
        if (row == null) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "预结算快照不存在");
        }
        // Gate：非 ACTIVE 禁止改号，防止改到已结/已取消快照
        if (!YbInpatientPreSettle.STATUS_ACTIVE.equals(row.getStatus())) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "预结算快照状态非法，无法对齐就诊号");
        }
        // Gate：新号为空则无法对齐
        if (mdtrtId == null || mdtrtId.isBlank()) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "平台就诊号为空，无法对齐预结算快照");
        }
        String trimmed = mdtrtId.trim();
        // Pre：已一致则跳过写库
        if (trimmed.equals(row.getMdtrtId())) {
            return row;
        }
        // Cmd：只改 mdtrt_id，保留 2303 金额与 charge_item_ids
        row.setMdtrtId(trimmed);
        return inpatientPreSettleRepository.save(row);
    }

    /**
     * 按主键查找预结算快照。
     *
     * @param id 预结算快照主键
     * @return 快照实体；id 为空或未找到时返回 {@code null}
     */
    public YbInpatientPreSettle findById(Long id) {
        if (id == null) {
            return null;
        }
        return inpatientPreSettleRepository.findById(id).orElse(null);
    }

    /**
     * 按主键与租户查找预结算快照。
     *
     * @param id       预结算快照主键
     * @param tenantId 租户 ID
     * @return 快照实体；id 为空或未找到时返回空
     */
    public java.util.Optional<YbInpatientPreSettle> findOptionalByIdAndTenant(Long id, Long tenantId) {
        if (id == null) {
            return java.util.Optional.empty();
        }
        return inpatientPreSettleRepository.findFirstByIdAndTenantIdAndIsDeletedFalse(id, tenantId);
    }

    /**
     * 按支付草稿 ID 查找最新预结算快照（优先 SETTLED，其次 ACTIVE）。
     *
     * @param paymentDraftId 支付草稿 ID
     * @param tenantId       租户 ID
     * @return 最新快照；参数为空或未找到时返回 {@code null}
     */
    public YbInpatientPreSettle findLatestByPaymentDraftId(Long paymentDraftId, Long tenantId) {
        if (paymentDraftId == null) {
            return null;
        }
        Optional<YbInpatientPreSettle> settled = inpatientPreSettleRepository
            .findFirstByPaymentDraftIdAndStatusAndTenantIdAndIsDeletedFalseOrderByCreatedAtDesc(
                paymentDraftId, YbInpatientPreSettle.STATUS_SETTLED, tenantId);
        if (settled.isPresent()) {
            return settled.get();
        }
        return inpatientPreSettleRepository
            .findFirstByPaymentDraftIdAndStatusAndTenantIdAndIsDeletedFalseOrderByCreatedAtDesc(
                paymentDraftId, YbInpatientPreSettle.STATUS_ACTIVE, tenantId)
            .orElse(null);
    }
}
