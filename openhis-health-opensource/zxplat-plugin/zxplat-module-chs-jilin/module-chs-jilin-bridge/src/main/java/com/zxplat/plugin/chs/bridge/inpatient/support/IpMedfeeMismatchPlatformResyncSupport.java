/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inpatient.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;

import com.zxplat.plugin.chs.bridge.inpatient.invoker.Ip2302Invoker;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsFeeDetailBatchSupport;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleChargeLine;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleContext;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientFeeUpload;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadDomainService;
import com.zxplat.plugin.chs.gateway.client.InvokeContext;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 住院平台费用明细与院内账单对齐（差量撤 / 强制全撤）。
 *
 * <p>由 {@code IpInpatientPreSettleOrchestrator} 调用：
 * <ul>
 *   <li>指纹不一致（本地 UPLOADED 有多余流水或同流水金额变了）→
 *       {@link #diffRevokeFeesNotMatchingBill}：只 2302 差量流水并本地 REVOKED，保留已对齐行，避免长住院全量重传；</li>
 *   <li>2303「明细≠医疗费」强制对齐 → {@link #wipePlatformFeesAndRevokeLocalUploaded}
 *       （2302 {@code feedetl_sn=0000} + 本地 UPLOADED 全 REVOKED）。</li>
 * </ul>
 * 本地尚无 UPLOADED 的首传不预打 0000。出站「平台已无」类失败幂等放行；本地
 * {@code UPLOADED→REVOKED} 使用 {@code REQUIRES_NEW}。</p>
 */
@Component
@RequiredArgsConstructor
public class IpMedfeeMismatchPlatformResyncSupport {

    private static final Logger log = LoggerFactory.getLogger(IpMedfeeMismatchPlatformResyncSupport.class);

    private final Ip2302Invoker ip2302Invoker;
    private final YbInpatientFeeUploadDomainService feeUploadDomainService;

    /**
     * 是否为「费用明细与医疗费总额对不齐」（不限明细大于或小于医疗费）。
     *
     * <p>同时认平台错误码 {@code iptPsnSetlMgtBO_3139} 与常见中文文案变体，避免文案漂移时
     * 漏进全撤重传兜底。</p>
     *
     * @param ex 平台/业务异常
     * @return 命中对账类失败时 true
     */
    public boolean isMedfeeSumMismatch(RuntimeException ex) {
        // Gate：无异常
        if (ex == null) {
            return false;
        }
        String msg = ex.getMessage();
        // Gate：无文案
        if (isEmpty(msg)) {
            return false;
        }
        // Pre：省平台固定错误码（明细与医疗费不等）
        if (msg.contains("iptPsnSetlMgtBO_3139") || msg.contains("PsnSetlMgtBO_3139")) {
            return true;
        }
        // Pre：文案变体——费用明细 + 医疗费 + 不等
        if (msg.contains("费用明细") && msg.contains("医疗费") && msg.contains("不等")) {
            return true;
        }
        // Asm：历史精确三关键词（兼容旧日志）
        return msg.contains("费用明细总额") && msg.contains("医疗费总额") && msg.contains("不等");
    }

    /**
     * 差量撤销：仅撤「本地 UPLOADED 不在当前账单」或「同流水金额已变」的明细。
     *
     * <p>已对齐流水保留 UPLOADED，后续只 2301 待传。正确性约束：
     * <ul>
     *   <li>须撤流水覆盖<strong>全部</strong>本地已传 → 退回 {@link #wipePlatformFeesAndRevokeLocalUploaded}
     *       （0000 全清），避免「本地全撤但平台幽灵仍在」的半对齐；</li>
     *   <li>差量路径出站失败不落本地 REVOKED（先 2302 后写库），下次可重试；</li>
     *   <li>平台有、本地无的幽灵明细仍靠 2303 明细≠医疗费后的强制全清兜底。</li>
     * </ul>
     * </p>
     *
     * @param context       住院结算上下文（须含账单行、psnNo、contractBusNo）
     * @param mdtrtId       平台就诊号
     * @param invokeContext 出站上下文
     * @param tenantId      租户 ID
     * @param uploadedRows  预加载本地 UPLOADED；可空
     * @return 本地改为 REVOKED 的行数；无需差量撤时 0
     */
    public int diffRevokeFeesNotMatchingBill(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            Long tenantId,
            List<YbInpatientFeeUpload> uploadedRows) {
        // Gate：缺上下文无法 2302 / 标本地
        if (context == null || tenantId == null) {
            return 0;
        }
        if (isEmpty(mdtrtId) || isEmpty(context.getPsnNo()) || isEmpty(context.getContractBusNo())) {
            return 0;
        }
        // Pre：从本地已传相对当前账单算出须撤流水
        List<String> revokeFeedetlSns = this.collectRevokeFeedetlSns(context, uploadedRows);
        // Gate：无差量 → 不打空 2302
        if (revokeFeedetlSns.isEmpty()) {
            return 0;
        }
        int uploadedSnCount = this.countUploadedFeedetlSns(uploadedRows);
        // Gate：本地已传几乎/全部都要撤 → 0000 全清更干净，也能清掉本地看不见的平台幽灵
        if (uploadedSnCount > 0 && revokeFeedetlSns.size() >= uploadedSnCount) {
            log.info(
                "CHS ip fee upload diff revoke escalates to full wipe: encounterId={} revokeSnCount={} uploadedSnCount={}",
                context.getEncounterId(),
                revokeFeedetlSns.size(),
                uploadedSnCount);
            return this.wipePlatformFeesAndRevokeLocalUploaded(
                context, mdtrtId, invokeContext, tenantId);
        }
        String contractBusNo = context.getContractBusNo().trim();
        String visitId = mdtrtId.trim();
        String psnNo = context.getPsnNo().trim();
        // Cmd：按平台单批上限切分差量 2302；任一批非「已不存在」失败则整段抛出，下方本地态不写
        List<List<String>> batches = ChsFeeDetailBatchSupport.partition(
            revokeFeedetlSns, ChsFeeDetailBatchSupport.PLATFORM_MAX_FEEDTAIL_ROWS);
        for (List<String> batch : batches) {
            // Gate：空批跳过
            if (batch == null || batch.isEmpty()) {
                continue;
            }
            ip2302Invoker.revokeFeedetlSnsAllowingAbsent(
                contractBusNo, visitId, psnNo, batch, invokeContext);
        }
        // Cmd：仅差量流水本地 UPLOADED→REVOKED；仍在账单内的变价行下一拍会进待传 2301
        int revoked = feeUploadDomainService.markRevokedUploadedByFeedetlSns(revokeFeedetlSns, tenantId);
        log.info(
            "CHS ip fee upload diff revoke: encounterId={} mdtrtId={} revokeSnCount={} localRevoked={}",
            context.getEncounterId(),
            mdtrtId,
            revokeFeedetlSns.size(),
            revoked);
        return revoked;
    }

    /**
     * 平台全撤费用明细并清空本地 UPLOADED，供随后按最新账单 2301。
     *
     * <p>仅用于 2303 明细≠医疗费等强制对齐；日常指纹不一致请走
     * {@link #diffRevokeFeesNotMatchingBill}。出站与本地写库均为短步骤。</p>
     *
     * @param context       住院结算上下文（须含 psnNo、contractBusNo、encounterId）
     * @param mdtrtId       平台就诊号
     * @param invokeContext 出站上下文
     * @param tenantId      租户 ID
     * @return 本地改为 REVOKED 的行数；未执行出站时 0
     */
    public int wipePlatformFeesAndRevokeLocalUploaded(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            Long tenantId) {
        // Gate：缺上下文无法 2302 / 标本地
        if (context == null || context.getEncounterId() == null || tenantId == null) {
            return 0;
        }
        if (isEmpty(mdtrtId) || isEmpty(context.getPsnNo()) || isEmpty(context.getContractBusNo())) {
            return 0;
        }
        // Cmd：规范 0000 删除该就诊平台全部费用明细
        ip2302Invoker.revokeAllFeesOnVisit(
            context.getContractBusNo().trim(),
            mdtrtId.trim(),
            context.getPsnNo().trim(),
            invokeContext);
        // Cmd：本地 UPLOADED 全部 REVOKED，下一拍 2301 才能重传当前待结
        int revoked = feeUploadDomainService.markAllUploadedRevokedByEncounter(
            context.getEncounterId(), tenantId);
        log.info(
            "CHS 2303 medfee-mismatch platform resync: encounterId={} mdtrtId={} localRevoked={}",
            context.getEncounterId(),
            mdtrtId,
            revoked);
        return revoked;
    }

    /**
     * 收集须差量 2302 的流水：本地已传不在账单，或同流水金额与账单不等。
     *
     * <p>比对口径与编排 {@code isBillFingerprintMismatchWithLocalUploaded} 一致（{@code compareTo}），
     * 禁止差量判定与指纹门禁各写一套规则。</p>
     *
     * @param context      结算上下文（账单行）
     * @param uploadedRows 本地 UPLOADED
     * @return 去重后的待撤 feedetl_sn；无则空列表
     */
    private List<String> collectRevokeFeedetlSns(
            IpSettleContext context,
            List<YbInpatientFeeUpload> uploadedRows) {
        // Gate：无已传则无差量可撤
        if (uploadedRows == null || uploadedRows.isEmpty()) {
            return List.of();
        }
        Map<String, BigDecimal> billAmtByFeedetl = this.mapBillDetAmtByFeedetlSn(context);
        LinkedHashSet<String> revokeSns = new LinkedHashSet<>();
        for (YbInpatientFeeUpload row : uploadedRows) {
            // 跳过空行/无流水
            if (row == null || isEmpty(row.getFeedetlSn())) {
                continue;
            }
            String feedetlSn = row.getFeedetlSn().trim();
            BigDecimal billAmt = billAmtByFeedetl.get(feedetlSn);
            // Gate：已传不在当前账单 → 须撤
            if (billAmt == null) {
                revokeSns.add(feedetlSn);
                continue;
            }
            BigDecimal uploadedAmt = row.getDetItemFeeSumamt();
            // Gate：本地缺金额无法比对 → 保守撤后重传
            if (uploadedAmt == null) {
                revokeSns.add(feedetlSn);
                continue;
            }
            // Gate：同流水金额变了 → 须撤后按新金额 2301
            if (uploadedAmt.compareTo(billAmt) != 0) {
                revokeSns.add(feedetlSn);
            }
        }
        if (revokeSns.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(revokeSns);
    }

    /**
     * 统计本地 UPLOADED 中带非空流水号的条数（与差量集合比大小用）。
     *
     * @param uploadedRows 预加载 UPLOADED；可空
     * @return 有效流水条数
     */
    private int countUploadedFeedetlSns(List<YbInpatientFeeUpload> uploadedRows) {
        // Gate：空列表
        if (uploadedRows == null || uploadedRows.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (YbInpatientFeeUpload row : uploadedRows) {
            // 跳过空行/无流水
            if (row == null || isEmpty(row.getFeedetlSn())) {
                continue;
            }
            count++;
        }
        return count;
    }

    /**
     * 组装当前待结账单 {@code feedetl_sn → detItemFeeSumamt}。
     *
     * @param context 结算上下文
     * @return 流水号到金额；无账单行时为空 Map
     */
    private Map<String, BigDecimal> mapBillDetAmtByFeedetlSn(IpSettleContext context) {
        Map<String, BigDecimal> billAmtByFeedetl = new HashMap<>();
        // Gate：无上下文或无收费行
        if (context == null || context.getChargeLines() == null || context.getChargeLines().isEmpty()) {
            return billAmtByFeedetl;
        }
        for (IpSettleChargeLine line : context.getChargeLines()) {
            // 跳过空行/无流水
            if (line == null || isEmpty(line.getFeedetlSn())) {
                continue;
            }
            // Asm：后写覆盖同流水
            billAmtByFeedetl.put(line.getFeedetlSn().trim(), line.getDetItemFeeSumamt());
        }
        return billAmtByFeedetl;
    }
}
