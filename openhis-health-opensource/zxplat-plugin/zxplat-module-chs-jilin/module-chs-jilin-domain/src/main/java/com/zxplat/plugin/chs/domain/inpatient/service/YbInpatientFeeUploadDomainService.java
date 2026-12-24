/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.inpatient.service;

import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleChargeLine;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientFeeUpload;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientPreSettle;
import com.zxplat.plugin.chs.domain.inpatient.repository.YbInpatientFeeUploadRepository;
import com.zxplat.plugin.chs.domain.inpatient.result.IpFeeLineCutResult;
import com.zxplat.plugin.chs.domain.platform.model.ChsFeeUploadResultRow;
import com.zxplat.plugin.chs.domain.settlement.YbFeeUploadStatus;
import com.zxplat.plugin.chs.domain.settlement.service.ChargeBatchLifecycle;
import com.zxplat.plugin.chs.domain.settlement.support.ChargeItemIdsSupport;
import com.zxplat.plugin.chs.domain.settlement.support.FeeUploadResultApplier;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 住院费用上传行（{@code yb_inpatient_fee_upload}）写服务。
 *
 * <p>负责 2301 落库、2302/自愈/换号后的本地 {@code REVOKED}，以及正式结算态迁移。
 * 凡「平台已成功、后续步骤可能失败」的本地态变更须 {@code REQUIRES_NEW}，
 * 与外层预结算事务解耦。</p>
 */
@Service
@RequiredArgsConstructor
public class YbInpatientFeeUploadDomainService {

    private final YbInpatientFeeUploadRepository feeUploadRepository;
    private final ChargeBatchLifecycle chargeBatchLifecycle;

    /**
     * 将 2301 费用上传结果逐行 upsert 至 {@code yb_inpatient_fee_upload}。
     *
     * <p>使用 {@code REQUIRES_NEW}：平台 2301 已成功后若后续 2303 失败回滚，本地上传态仍保留，
     * 避免重试再传同 {@code feedetl_sn} 触发平台 feeListDBO_41 重复主键。
     * 套餐子项各落子账单 {@code charge_item_id}；落库以现网
     * {@code uk_yb_ip_fee_upload_charge_item} 为准<strong>优先按收费项复用行</strong>，
     * {@code feedetl_sn} 为辅键。交叉占用软删 / 换号只记「待腾 UK」；
     * <strong>仅在本批即将 INSERT 新行时才 flush 一次</strong>并按流水重查，
     * 禁止逐行 flush（长住院上百行会打满同步库）。粘性展开命中时整批多为 UPDATE，零中途 flush。
     * 本批流水与收费项一次 {@code IN} 预取再写。</p>
     *
     * @param encounterId          就诊 ID
     * @param mdtrtId              平台就诊 ID
     * @param lines                待落库收费明细
     * @param resultBySn           平台返回结果（按 feedetl_sn 索引）
     * @param fallbackOutputJson   平台原始应答 JSON（无逐行结果时兜底）
     * @param tenantId             租户 ID
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void persistFrom2301(
        Long encounterId,
        String mdtrtId,
        List<IpSettleChargeLine> lines,
        Map<String, ChsFeeUploadResultRow> resultBySn,
        String fallbackOutputJson,
        Long tenantId) {
        // 前置校验：无明细或无租户则无法落上传缓存
        if (lines == null || lines.isEmpty() || tenantId == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        // Pre：同批仅在「即将 INSERT 且曾腾 UK」时 flush 一次，禁止逐行刷库
        PersistUkFlushState flushState = new PersistUkFlushState();
        // 加载/组装：本批流水号 + 收费项去重，一次 IN 预取已有行
        LinkedHashSet<String> feedetlSns = new LinkedHashSet<>();
        LinkedHashSet<Long> chargeItemIds = new LinkedHashSet<>();
        for (IpSettleChargeLine line : lines) {
            // 跳过空行
            if (line == null) {
                continue;
            }
            if (line.getFeedetlSn() != null && !line.getFeedetlSn().isBlank()) {
                feedetlSns.add(line.getFeedetlSn().trim());
            }
            if (line.getChargeItemId() != null) {
                chargeItemIds.add(line.getChargeItemId());
            }
        }
        Map<String, YbInpatientFeeUpload> existingBySn = new HashMap<>();
        if (!feedetlSns.isEmpty()) {
            List<YbInpatientFeeUpload> existingRows =
                feeUploadRepository.findAllByFeedetlSnInAndTenantIdAndIsDeletedFalse(feedetlSns, tenantId);
            if (existingRows != null) {
                for (YbInpatientFeeUpload existing : existingRows) {
                    // 跳过空实体/无流水
                    if (existing == null || existing.getFeedetlSn() == null || existing.getFeedetlSn().isBlank()) {
                        continue;
                    }
                    existingBySn.put(existing.getFeedetlSn().trim(), existing);
                }
            }
        }
        Map<Long, YbInpatientFeeUpload> existingByChargeItem = new HashMap<>();
        if (!chargeItemIds.isEmpty()) {
            List<YbInpatientFeeUpload> existingItemRows =
                feeUploadRepository.findAllByChargeItemIdInAndTenantIdAndIsDeletedFalse(
                    chargeItemIds, tenantId);
            if (existingItemRows != null) {
                for (YbInpatientFeeUpload existing : existingItemRows) {
                    // 跳过空实体/无收费项；同键多历史行保留首条（UK 现网一行一键）
                    if (existing == null || existing.getChargeItemId() == null) {
                        continue;
                    }
                    existingByChargeItem.putIfAbsent(existing.getChargeItemId(), existing);
                }
            }
        }
        for (IpSettleChargeLine line : lines) {
            // 跳过缺收费项或流水的行，避免写半截缓存
            if (line == null || line.getChargeItemId() == null || line.getFeedetlSn() == null
                || line.getFeedetlSn().isBlank()) {
                continue;
            }
            String feedetlSn = line.getFeedetlSn().trim();
            Long chargeItemId = line.getChargeItemId();
            // 加载/组装：收费项 UK 优先解析目标行，必要时软删交叉占用的 REVOKED 流水壳
            YbInpatientFeeUpload row = this.resolvePersistRow(
                chargeItemId, feedetlSn, existingByChargeItem, existingBySn, now, tenantId, flushState);
            String previousSn = row.getFeedetlSn();
            Long previousChargeItemId = row.getChargeItemId();
            row.setEncounterId(encounterId);
            row.setChargeItemId(chargeItemId);
            row.setFeedetlSn(feedetlSn);
            row.setMdtrtId(mdtrtId);
            row.setDetItemFeeSumamt(line.getDetItemFeeSumamt());
            chargeBatchLifecycle.markInpatientFeeUploaded(row);
            ChsFeeUploadResultRow platformRow = null;
            if (resultBySn != null) {
                platformRow = resultBySn.get(feedetlSn);
            }
            FeeUploadResultApplier.applyToInpatientRow(row, platformRow);
            FeeUploadResultApplier.applyFallbackJson(row, fallbackOutputJson);
            row.setUploadedAt(now);
            row.setTenantId(tenantId);
            // 持久化：单行 save；同批后续行靠预取 Map 看到最新键
            feeUploadRepository.save(row);
            this.reindexPersistMaps(
                existingByChargeItem,
                existingBySn,
                row,
                previousChargeItemId,
                previousSn,
                chargeItemId,
                feedetlSn);
            // Pre：换号只记账，等真正 INSERT 再 flush（粘性命中时本批通常零 flush）
            if (previousSn != null
                && !previousSn.isBlank()
                && !previousSn.trim().equals(feedetlSn)) {
                flushState.pendingUkFree = true;
            }
        }
    }

    /**
     * 本批 2301 落库的 UK 腾位延迟 flush 状态（避免逐行刷库）。
     */
    private static final class PersistUkFlushState {
        /** 已有软删壳或换号尚未刷进库；即将 INSERT 时才 flush。 */
        private boolean pendingUkFree;
    }

    /**
     * 解析 2301 落库目标行：收费项 UK 优先，流水号辅键；交叉占用时软删已撤流水壳。
     *
     * <p>全撤后若展开未粘性复用历史流水而重编号，旧 {@code REVOKED} 行仍占
     * {@code uk_yb_ip_fee_upload_charge_item} / {@code uk_yb_ip_fee_upload_feedetl}。
     * 软删/换号只标 {@link PersistUkFlushState#pendingUkFree}；真正 INSERT 前才 flush+重查。</p>
     *
     * @param chargeItemId         本行收费项
     * @param feedetlSn            本行流水号
     * @param existingByChargeItem 收费项预取索引（可被本方法改写）
     * @param existingBySn         流水预取索引（可被本方法改写）
     * @param now                  当前时间（新建/软删）
     * @param tenantId             租户（新建前按流水重查）
     * @param flushState           本批延迟 flush 状态
     * @return 可写实体；never null
     */
    private YbInpatientFeeUpload resolvePersistRow(
        Long chargeItemId,
        String feedetlSn,
        Map<Long, YbInpatientFeeUpload> existingByChargeItem,
        Map<String, YbInpatientFeeUpload> existingBySn,
        LocalDateTime now,
        Long tenantId,
        PersistUkFlushState flushState) {
        YbInpatientFeeUpload rowByItem = existingByChargeItem.get(chargeItemId);
        YbInpatientFeeUpload rowBySn = existingBySn.get(feedetlSn);
        // 流水壳与收费项行不是同一实体 → 腾出流水 UK，禁止把流水壳改写成已占用 charge_item_id
        if (rowByItem != null && rowBySn != null && !samePersistRow(rowByItem, rowBySn)) {
            this.retireConflictingSnShell(rowBySn, existingByChargeItem, existingBySn, now, flushState);
            rowBySn = null;
        }
        YbInpatientFeeUpload row = rowByItem;
        // 收费项尚无行：退回流水号命中（同流水幂等对齐）
        if (row == null) {
            row = rowBySn;
        }
        // 收费项与流水皆无行：有待腾 UK 则 flush 后重查，否则直接新建
        if (row == null) {
            row = this.resolveNewPersistRowAfterFlush(
                chargeItemId, feedetlSn, existingByChargeItem, existingBySn, now, tenantId, flushState);
        }
        // 新行/选定行写入索引，同批重复键复用同一实体
        existingByChargeItem.put(chargeItemId, row);
        existingBySn.put(feedetlSn, row);
        return row;
    }

    /**
     * 预取未命中时：若本批曾腾 UK 则 flush 一次再按流水重查；否则直接新建（零额外库往返）。
     *
     * @param chargeItemId         本行收费项
     * @param feedetlSn            本行流水号
     * @param existingByChargeItem 收费项索引
     * @param existingBySn         流水索引
     * @param now                  新建时间
     * @param tenantId             租户
     * @param flushState           延迟 flush 状态
     * @return 可写实体；never null
     */
    private YbInpatientFeeUpload resolveNewPersistRowAfterFlush(
        Long chargeItemId,
        String feedetlSn,
        Map<Long, YbInpatientFeeUpload> existingByChargeItem,
        Map<String, YbInpatientFeeUpload> existingBySn,
        LocalDateTime now,
        Long tenantId,
        PersistUkFlushState flushState) {
        YbInpatientFeeUpload row = null;
        // Pre：仅当同批已软删/换号尚未刷库时才 flush+重查，避免粘性命中路径无谓同步
        if (flushState != null && flushState.pendingUkFree) {
            feeUploadRepository.flush();
            flushState.pendingUkFree = false;
            if (tenantId != null) {
                Optional<YbInpatientFeeUpload> found = feeUploadRepository
                    .findFirstByFeedetlSnAndTenantIdAndIsDeletedFalse(feedetlSn, tenantId);
                if (found.isPresent()) {
                    row = found.get();
                }
            }
        }
        // 库中仍无此流水（或无需 flush）：新建上传缓存
        if (row == null) {
            row = new YbInpatientFeeUpload();
            row.setCreatedAt(now);
            return row;
        }
        // Pre：重查命中后同步进预取 Map，供同批后续行看见
        existingBySn.put(feedetlSn, row);
        if (row.getChargeItemId() != null) {
            existingByChargeItem.putIfAbsent(row.getChargeItemId(), row);
        }
        // 若重查行挂着别的收费项，且本行收费项索引仍空，下面调用方会改写 charge_item_id
        if (existingByChargeItem.get(chargeItemId) == null) {
            existingByChargeItem.put(chargeItemId, row);
        }
        return row;
    }

    /**
     * 软删与目标收费项交叉占用的流水壳（仅 REVOKED/FAILED；仍 UPLOADED/SETTLED 则拒写）。
     *
     * @param snShell              占用目标流水号的另一收费项行
     * @param existingByChargeItem 收费项索引
     * @param existingBySn         流水索引
     * @param now                  软删时间
     */
    private void retireConflictingSnShell(
        YbInpatientFeeUpload snShell,
        Map<Long, YbInpatientFeeUpload> existingByChargeItem,
        Map<String, YbInpatientFeeUpload> existingBySn,
        LocalDateTime now,
        PersistUkFlushState flushState) {
        String status = snShell.getUploadStatus();
        // 平台侧可能仍有效的行禁止静默软删，避免本地丢 UPLOADED
        if (YbFeeUploadStatus.UPLOADED.equals(status) || YbFeeUploadStatus.SETTLED.equals(status)) {
            throw new BusinessException(
                ChsErrorCodes.PLATFORM_FAILED,
                "费用上传行流水号与收费项交叉占用（feedetl_sn="
                    + snShell.getFeedetlSn()
                    + ", charge_item_id="
                    + snShell.getChargeItemId()
                    + " 仍为 "
                    + status
                    + "）；请先费用明细全撤后再预结算。");
        }
        snShell.setIsDeleted(true);
        snShell.setDeletedAt(now);
        feeUploadRepository.save(snShell);
        // Pre：只记账待腾 UK，等本批真正 INSERT 再 flush（禁止此处逐壳刷库）
        if (flushState != null) {
            flushState.pendingUkFree = true;
        }
        // 从流水索引摘掉本壳，供本批后续行占用该 feedetl_sn
        if (snShell.getFeedetlSn() != null && !snShell.getFeedetlSn().isBlank()) {
            String sn = snShell.getFeedetlSn().trim();
            if (samePersistRow(existingBySn.get(sn), snShell)) {
                existingBySn.remove(sn);
            }
        }
        // 从收费项索引摘掉本壳，避免后续误复用已软删实体
        if (snShell.getChargeItemId() != null
            && samePersistRow(existingByChargeItem.get(snShell.getChargeItemId()), snShell)) {
            existingByChargeItem.remove(snShell.getChargeItemId());
        }
    }

    /**
     * 落库后同步预取 Map：旧键若仍指向本行则摘掉，新键挂上本行。
     *
     * @param existingByChargeItem 收费项索引
     * @param existingBySn         流水索引
     * @param row                  刚落库行
     * @param previousChargeItemId 写前收费项；可空
     * @param previousSn           写前流水；可空
     * @param chargeItemId         写后收费项
     * @param feedetlSn            写后流水
     */
    private void reindexPersistMaps(
        Map<Long, YbInpatientFeeUpload> existingByChargeItem,
        Map<String, YbInpatientFeeUpload> existingBySn,
        YbInpatientFeeUpload row,
        Long previousChargeItemId,
        String previousSn,
        Long chargeItemId,
        String feedetlSn) {
        // 收费项已换键：摘掉旧 charge_item 索引，防止同批再命中旧键
        if (previousChargeItemId != null
            && !Objects.equals(previousChargeItemId, chargeItemId)
            && samePersistRow(existingByChargeItem.get(previousChargeItemId), row)) {
            existingByChargeItem.remove(previousChargeItemId);
        }
        // 流水已换号：摘掉旧 feedetl_sn 索引，释放辅键给兄弟行
        if (previousSn != null
            && !previousSn.isBlank()
            && !previousSn.trim().equals(feedetlSn)
            && samePersistRow(existingBySn.get(previousSn.trim()), row)) {
            existingBySn.remove(previousSn.trim());
        }
        existingByChargeItem.put(chargeItemId, row);
        existingBySn.put(feedetlSn, row);
    }

    /**
     * 是否同一持久化行（含尚未落库的同引用新实体）。
     *
     * @param left  左侧行；可空
     * @param right 右侧行；可空
     * @return 同引用或同主键时 true
     */
    private static boolean samePersistRow(YbInpatientFeeUpload left, YbInpatientFeeUpload right) {
        // 任一侧空则不可能同行为
        if (left == null || right == null) {
            return false;
        }
        // 同引用（含本批新建尚未落库实体）
        if (left == right) {
            return true;
        }
        // 任一侧无主键则只能靠引用相等，已在上分支处理
        if (left.getId() == null || right.getId() == null) {
            return false;
        }
        return left.getId().equals(right.getId());
    }

    /**
     * 持久化单条住院费用上传行。
     *
     * @param row 费用上传实体
     */
    public void save(YbInpatientFeeUpload row) {
        feeUploadRepository.save(row);
    }

    /**
     * 按本批收费项读取已上传行的 2301 分割，供预结算透传行级报销估算。
     *
     * <p>只查本批 ids（含套餐多 feedetl）；禁止按就诊拉全量上传行，避免长住院拖慢预结。</p>
     *
     * @param chargeItemIds 本批收费项主键
     * @param tenantId      租户 ID
     * @return 行级分割列表；无则空列表
     */
    public List<IpFeeLineCutResult> listFeeLineCutsByChargeItemIds(
        Collection<Long> chargeItemIds, Long tenantId) {
        if (chargeItemIds == null || chargeItemIds.isEmpty() || tenantId == null) {
            return List.of();
        }
        List<YbInpatientFeeUpload> rows = feeUploadRepository
            .findAllByChargeItemIdInAndTenantIdAndIsDeletedFalse(chargeItemIds, tenantId);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<IpFeeLineCutResult> cuts = new ArrayList<>(rows.size());
        // Asm：只透传本批 UPLOADED 行的估算字段；已撤销/已结算行不参与权重
        for (YbInpatientFeeUpload row : rows) {
            if (row == null || row.getChargeItemId() == null) {
                continue;
            }
            if (!YbFeeUploadStatus.UPLOADED.equals(row.getUploadStatus())) {
                continue;
            }
            cuts.add(new IpFeeLineCutResult()
                .setChargeItemId(row.getChargeItemId())
                .setDetItemFeeSumamt(row.getDetItemFeeSumamt())
                .setSelfpayProp(row.getSelfpayProp())
                .setFulamtOwnpayAmt(row.getFulamtOwnpayAmt())
                .setOverlmtAmt(row.getOverlmtAmt())
                .setPreselfpayAmt(row.getPreselfpayAmt())
                .setInscpScpAmt(row.getInscpScpAmt())
                .setChrgitmLv(row.getChrgitmLv()));
        }
        return cuts;
    }

    /**
     * 将预结算快照关联的已上传费用行标记为已结算。
     *
     * <p>快照若仍记父账单 id，调用方须先展开为子账单 id（与 fee_upload.charge_item_id 口径一致）。</p>
     *
     * @param pre      预结算快照
     * @param tenantId 租户 ID
     */
    public void markSettledByPreSettle(YbInpatientPreSettle pre, Long tenantId) {
        this.markSettledByChargeItemIds(ChargeItemIdsSupport.parseIds(pre.getChargeItemIds()), tenantId);
    }

    /**
     * 按收费项主键将仍为 {@code UPLOADED} 的住院费用上传行标为已结算。
     *
     * <p>一次 {@code charge_item_id IN} 预取 + {@code saveAll}；禁止按行查写
     * （出院全结数百行时逐条 save 会把确认结算拖到分钟级）。</p>
     *
     * @param chargeItemIds fee_upload 口径主键（套餐为子账单 id）
     * @param tenantId      租户 ID
     */
    public void markSettledByChargeItemIds(List<Long> chargeItemIds, Long tenantId) {
        // Gate：无 id 或租户则无行可改
        List<YbInpatientFeeUpload> rows = this.listRowsByChargeItemIds(chargeItemIds, tenantId);
        if (rows.isEmpty()) {
            return;
        }
        List<YbInpatientFeeUpload> toSave = new ArrayList<>();
        for (YbInpatientFeeUpload row : rows) {
            // Gate：空行跳过
            if (row == null) {
                continue;
            }
            // Pre：仅 UPLOADED 可进 SETTLED
            if (!YbFeeUploadStatus.UPLOADED.equals(row.getUploadStatus())) {
                continue;
            }
            // Cmd：状态机迁移后纳入本批写库
            chargeBatchLifecycle.markInpatientFeeSettled(row);
            toSave.add(row);
        }
        // 持久化：同批一次刷库，避免 N 次独立 flush
        if (!toSave.isEmpty()) {
            feeUploadRepository.saveAll(toSave);
        }
    }

    /**
     * 将预结算快照关联的费用行标记为结算撤销。
     *
     * <p>快照若仍记父账单 id，调用方须先展开为子账单 id。</p>
     *
     * @param pre      预结算快照
     * @param tenantId 租户 ID
     */
    public void markSettleRevokedByPreSettle(YbInpatientPreSettle pre, Long tenantId) {
        this.markSettleRevokedByChargeItemIds(ChargeItemIdsSupport.parseIds(pre.getChargeItemIds()), tenantId);
    }

    /**
     * 按收费项主键将 {@code SETTLED}/{@code UPLOADED} 住院费用上传行标为结算撤销。
     *
     * <p>一次 {@code IN} 预取 + {@code saveAll}，与 {@link #markSettledByChargeItemIds} 同口径。</p>
     *
     * @param chargeItemIds fee_upload 口径主键（套餐为子账单 id）
     * @param tenantId      租户 ID
     */
    public void markSettleRevokedByChargeItemIds(List<Long> chargeItemIds, Long tenantId) {
        // Gate：无 id 或租户则无行可改
        List<YbInpatientFeeUpload> rows = this.listRowsByChargeItemIds(chargeItemIds, tenantId);
        if (rows.isEmpty()) {
            return;
        }
        List<YbInpatientFeeUpload> toSave = new ArrayList<>();
        for (YbInpatientFeeUpload row : rows) {
            // Gate：空行跳过
            if (row == null) {
                continue;
            }
            // Pre：仅已结/已传可落到结算撤销
            if (!YbFeeUploadStatus.SETTLED.equals(row.getUploadStatus())
                && !YbFeeUploadStatus.UPLOADED.equals(row.getUploadStatus())) {
                continue;
            }
            // Cmd：结算撤销态迁移后纳入本批写库
            chargeBatchLifecycle.markInpatientFeeSettleRevoked(row);
            toSave.add(row);
        }
        // 持久化：同批一次刷库
        if (!toSave.isEmpty()) {
            feeUploadRepository.saveAll(toSave);
        }
    }

    /**
     * 批量将指定收费项对应的住院费用上传行标记为已撤销（供换新 mdtrt 后重传 2301）。
     *
     * <p>使用 {@code REQUIRES_NEW} 先提交并释放行锁：随后 {@link #persistFrom2301} 同为
     * {@code REQUIRES_NEW}，若本方法挂在外层事务未提交则会对同一行死等，预结算卡在 2301 成功之后。</p>
     *
     * @param chargeItemIds 收费项 ID
     * @param tenantId      租户 ID
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markRevokedByChargeItemIds(List<Long> chargeItemIds, Long tenantId) {
        // Gate：无 id 或租户则无行可改
        List<YbInpatientFeeUpload> rows = this.listRowsByChargeItemIds(chargeItemIds, tenantId);
        if (rows.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        List<YbInpatientFeeUpload> toSave = new ArrayList<>(rows.size());
        for (YbInpatientFeeUpload row : rows) {
            // Gate：空行跳过
            if (row == null) {
                continue;
            }
            // Cmd：换号/重传前本地撤销；uploadedAt 记录本批撤销时刻
            chargeBatchLifecycle.markInpatientFeeRevoked(row);
            row.setUploadedAt(now);
            toSave.add(row);
        }
        // 持久化：REQUIRES_NEW 内一次 saveAll，尽快释放行锁供随后 2301
        if (!toSave.isEmpty()) {
            feeUploadRepository.saveAll(toSave);
        }
    }

    /**
     * 2302 出站成功后，按流水号将本地上传行标为 {@code REVOKED}。
     *
     * <p>使用 {@code REQUIRES_NEW}：平台 2302 已成功后若后续 2303 失败回滚，本地仍须保留
     * {@code REVOKED}，否则预结算会反复把已删收费项当孤儿再撤，且本地 {@code UPLOADED}
     * 合计大于本次 {@code medfee_sumamt}，再次撞「费用明细总额与医疗费总额不等」。
     * 新事务内按 {@code feedetl_sn}+租户重载再写，禁止直接 save 外层会话实体。</p>
     *
     * @param uploads 2302 已出站的上传行（取 feedetl_sn / tenantId；可含 SETTLED）
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markRevokedByUploads(List<YbInpatientFeeUpload> uploads) {
        // Gate：无入参则无本地态可改
        if (uploads == null || uploads.isEmpty()) {
            return;
        }
        // Pre：从入参抽流水号与租户，供新事务按库重载（避免挂外层 PersistenceContext）
        LinkedHashSet<String> feedetlSns = new LinkedHashSet<>();
        Long tenantId = null;
        for (YbInpatientFeeUpload upload : uploads) {
            // Pre：空行跳过
            if (upload == null) {
                continue;
            }
            // Pre：租户取首个非空，同批 2302 行属同一租户
            if (tenantId == null && upload.getTenantId() != null) {
                tenantId = upload.getTenantId();
            }
            if (isNotEmpty(upload.getFeedetlSn())) {
                feedetlSns.add(upload.getFeedetlSn().trim());
            }
        }
        // Gate：缺流水或租户无法按 uk 定位行
        if (feedetlSns.isEmpty() || tenantId == null) {
            return;
        }
        // Pre：按流水号一次 IN 重载，禁止逐 sn 查库
        List<YbInpatientFeeUpload> rows = feeUploadRepository
            .findAllByFeedetlSnInAndTenantIdAndIsDeletedFalse(feedetlSns, tenantId);
        if (rows == null || rows.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        List<YbInpatientFeeUpload> toSave = new ArrayList<>();
        for (YbInpatientFeeUpload row : rows) {
            // Gate：空行跳过
            if (row == null) {
                continue;
            }
            // Pre：已 REVOKED 幂等跳过，避免无意义写库
            if (YbFeeUploadStatus.REVOKED.equals(row.getUploadStatus())) {
                continue;
            }
            // Cmd：2305 已把正式结算行标 REVOKED；若 2302 先于该标记执行，SETTLED 也须能落到 REVOKED
            chargeBatchLifecycle.markInpatientFeeSettleRevoked(row);
            row.setUploadedAt(now);
            toSave.add(row);
        }
        // 持久化：新事务内一次 saveAll
        if (!toSave.isEmpty()) {
            feeUploadRepository.saveAll(toSave);
        }
    }

    /**
     * 按费用流水号将仍为 {@code UPLOADED} 的行标为 {@code REVOKED}（仅本地态，不出站 2302）。
     *
     * <p>供 2303「明细总额&lt;医疗费总额」自愈：旧版多行 2301 撞 feeListDBO_41 后整批假成功留下的
     * 幽灵 UPLOADED，须先本地撤销才能重新进待传集。使用 {@code REQUIRES_NEW} 与
     * {@link #persistFrom2301} 同口径，避免外层回滚吞掉自愈。</p>
     *
     * @param feedetlSns 费用明细流水号
     * @param tenantId   租户 ID
     * @return 实际改为 REVOKED 的行数
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int markRevokedUploadedByFeedetlSns(List<String> feedetlSns, Long tenantId) {
        // Gate：参数不全则无操作
        if (feedetlSns == null || feedetlSns.isEmpty() || tenantId == null) {
            return 0;
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String sn : feedetlSns) {
            if (isNotEmpty(sn)) {
                unique.add(sn.trim());
            }
        }
        // Gate：去空后无流水号
        if (unique.isEmpty()) {
            return 0;
        }
        // Pre：按流水号一次 IN 预取幽灵 UPLOADED 行
        List<YbInpatientFeeUpload> rows = feeUploadRepository
            .findAllByFeedetlSnInAndTenantIdAndIsDeletedFalse(unique, tenantId);
        if (rows == null || rows.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now();
        List<YbInpatientFeeUpload> toSave = new ArrayList<>();
        for (YbInpatientFeeUpload row : rows) {
            // Gate：空行跳过
            if (row == null) {
                continue;
            }
            // Pre：仅清扫仍 UPLOADED 的幽灵行，已 SETTLED/REVOKED 不动
            if (!YbFeeUploadStatus.UPLOADED.equals(row.getUploadStatus())) {
                continue;
            }
            // Cmd：本地自愈撤销，不写出站
            chargeBatchLifecycle.markInpatientFeeRevoked(row);
            row.setUploadedAt(now);
            toSave.add(row);
        }
        // 持久化：同批一次写库
        if (!toSave.isEmpty()) {
            feeUploadRepository.saveAll(toSave);
        }
        return toSave.size();
    }

    /**
     * 将就诊下全部仍为 {@code UPLOADED} 的行标为 {@code REVOKED}（仅本地，不出站）。
     *
     * <p>供平台 2302 {@code feedetl_sn=0000} 全撤后的重同步：本地须先清空上传态，
     * 才能把当前待结费用重新 2301。使用 {@code REQUIRES_NEW}，避免外层 2303 失败回滚。</p>
     *
     * @param encounterId 就诊主键
     * @param tenantId    租户 ID
     * @return 实际改为 REVOKED 的行数
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int markAllUploadedRevokedByEncounter(Long encounterId, Long tenantId) {
        // Gate：缺主键无法查行
        if (encounterId == null || tenantId == null) {
            return 0;
        }
        List<YbInpatientFeeUpload> uploaded = feeUploadRepository
            .findAllByEncounterIdAndUploadStatusAndTenantIdAndIsDeletedFalse(
                encounterId, YbFeeUploadStatus.UPLOADED, tenantId);
        // Gate：无 UPLOADED 行
        if (uploaded == null || uploaded.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now();
        List<YbInpatientFeeUpload> toSave = new ArrayList<>(uploaded.size());
        for (YbInpatientFeeUpload row : uploaded) {
            // Gate：空行跳过
            if (row == null) {
                continue;
            }
            // Cmd：仅 UPLOADED → REVOKED（列表已按状态过滤，再幂等一层）
            chargeBatchLifecycle.markInpatientFeeRevoked(row);
            row.setUploadedAt(now);
            toSave.add(row);
        }
        // 持久化：全撤本地态一次 saveAll（2302 feedetl_sn=0000 后重传前）
        if (!toSave.isEmpty()) {
            feeUploadRepository.saveAll(toSave);
        }
        return toSave.size();
    }

    /**
     * 按收费项主键批量列出未软删上传行（去空后一次 {@code IN}）。
     *
     * @param chargeItemIds 收费项主键集合
     * @param tenantId      租户 ID
     * @return 上传行；参数无效或无命中时空列表
     */
    private List<YbInpatientFeeUpload> listRowsByChargeItemIds(
            Collection<Long> chargeItemIds, Long tenantId) {
        // Gate：无集合或租户则无行
        if (chargeItemIds == null || chargeItemIds.isEmpty() || tenantId == null) {
            return List.of();
        }
        LinkedHashSet<Long> distinctIds = new LinkedHashSet<>();
        for (Long chargeItemId : chargeItemIds) {
            // 跳过空主键，避免 IN 含 null
            if (chargeItemId == null) {
                continue;
            }
            distinctIds.add(chargeItemId);
        }
        // Gate：去空后无主键
        if (distinctIds.isEmpty()) {
            return List.of();
        }
        List<YbInpatientFeeUpload> rows = feeUploadRepository
            .findAllByChargeItemIdInAndTenantIdAndIsDeletedFalse(distinctIds, tenantId);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        return rows;
    }
}
