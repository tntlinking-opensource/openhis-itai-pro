/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inpatient.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientFeeUpload;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadDomainService;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadQueryService;
import com.zxplat.plugin.chs.domain.invoke.entity.YbInvokeLog;
import com.zxplat.plugin.chs.domain.invoke.service.YbInvokeLogQueryService;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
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
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 住院 2303「费用明细总额 &lt; 医疗费总额」高频自愈。
 *
 * <p>脏数据形态：多行 2301 撞 feeListDBO_41 后整批假标本地 UPLOADED，平台整批回滚，
 * 仅「新费用」未落库。自愈只撤销<strong>幽灵行</strong>（无平台回执、且同收费项无已回执兄弟流水），
 * 优先按差额精确匹配，避免误撤已在平台的切片、减少二次出站。</p>
 */
@Component
@RequiredArgsConstructor
public class IpMedfeeMismatchHealSupport {

    private static final Logger log = LoggerFactory.getLogger(IpMedfeeMismatchHealSupport.class);

    /** 2301 请求体中费用流水号字段。 */
    private static final Pattern FEEDTL_SN_IN_REQUEST =
        Pattern.compile("\"feedetl_sn\"\\s*:\\s*\"([^\"]+)\"");

    /** 2303 错误文案：平台费用明细合计（整数或小数）。 */
    private static final Pattern DETAIL_AMT_IN_ERR =
        Pattern.compile("费用明细总额\\s*([0-9]+(\\.[0-9]+)?)");

    /** 2303 错误文案：本次医疗费总额（整数或小数）。 */
    private static final Pattern MEDFEE_AMT_IN_ERR =
        Pattern.compile("医疗费总额\\s*([0-9]+(\\.[0-9]+)?)");

    /**
     * 自愈扫描近期 feeListDBO_41 失败批上限（日志已按 createdAt 降序）。
     * 旧版整批假成功可能留下多笔脏批，只吃最近一笔会漏撤。
     */
    private static final int MAX_DUPLICATE_2301_LOGS_TO_SCAN = 20;

    private final YbInvokeLogQueryService invokeLogQueryService;
    private final YbInpatientFeeUploadQueryService feeUploadQueryService;
    private final YbInpatientFeeUploadDomainService feeUploadDomainService;

    /**
     * 2303 金额对偶。
     *
     * @param detailAmt 平台费用明细总额
     * @param medfeeAmt 报文医疗费总额
     */
    public record MedfeeMismatchAmounts(BigDecimal detailAmt, BigDecimal medfeeAmt) {

        /**
         * 医疗费比平台明细多出的差额（幽灵上传常见）。
         *
         * @return medfee − detail；无法比较时 null
         */
        public BigDecimal gapWhenDetailLess() {
            if (detailAmt == null || medfeeAmt == null) {
                return null;
            }
            // Gate：明细不小于医疗费 → 非本自愈场景
            if (detailAmt.compareTo(medfeeAmt) >= 0) {
                return null;
            }
            return MonetaryAmountSupport.scaleSettle(medfeeAmt.subtract(detailAmt));
        }
    }

    /**
     * 2303 是否报「平台明细合计小于本次医疗费总额」。
     *
     * @param ex 平台/业务异常
     * @return 可解析且明细 &lt; 医疗费时 true；仅有文案无法解析金额时也 true（兼容）
     */
    public boolean isDetailLessThanMedfeeMismatch(RuntimeException ex) {
        // Gate：无异常
        if (ex == null) {
            return false;
        }
        String msg = ex.getMessage();
        // Gate：无文案
        if (isEmpty(msg)) {
            return false;
        }
        // Gate：须同时出现明细总额与医疗费总额不等
        if (!msg.contains("费用明细总额") || !msg.contains("医疗费总额") || !msg.contains("不等")) {
            return false;
        }
        MedfeeMismatchAmounts amounts = parseMismatchAmounts(msg);
        // Pre：能解析则强制 detail &lt; medfee，避免误触自愈
        if (amounts != null) {
            return amounts.gapWhenDetailLess() != null;
        }
        // Asm：文案命中但数字格式异常时仍允许自愈（历史脏数据优先解开）
        return true;
    }

    /**
     * 从近期失败 2301（feeListDBO_41）精确回收幽灵 UPLOADED。
     *
     * @param encounterId 就诊 ID
     * @param tenantId    租户 ID
     * @param mismatchEx  触发自愈的 2303 异常（用于解析差额）
     * @return 本地改为 REVOKED 的行数；无可愈为 0
     */
    public int revokeFalseUploadedFromDuplicate2301(
            Long encounterId,
            Long tenantId,
            RuntimeException mismatchEx) {
        // Gate：缺主键无法查日志
        if (encounterId == null || tenantId == null) {
            return 0;
        }
        List<YbInvokeLog> logs2301 = invokeLogQueryService.listByEncounterIdAndInfno(
            encounterId, ChsInfNo.INPATIENT_FEE_UPLOAD, tenantId);
        // Gate：无 2301 日志
        if (logs2301 == null || logs2301.isEmpty()) {
            return 0;
        }
        // Pre：合并近期多笔 feeListDBO_41 失败批流水（降序，先近后远）
        LinkedHashSet<String> batchSnSet = new LinkedHashSet<>();
        int scannedDupLogs = 0;
        for (YbInvokeLog invokeLog : logs2301) {
            // Pre：只吃重复主键失败批
            if (!isDuplicateKeyFailed2301(invokeLog)) {
                continue;
            }
            scannedDupLogs++;
            List<String> sns = extractFeedetlSns(invokeLog.getRequestJson());
            for (String sn : sns) {
                if (isNotEmpty(sn)) {
                    batchSnSet.add(sn.trim());
                }
            }
            // Gate：扫满上限，避免长住院日志拖慢高频预结算
            if (scannedDupLogs >= MAX_DUPLICATE_2301_LOGS_TO_SCAN) {
                break;
            }
        }
        List<String> batchSns = new ArrayList<>(batchSnSet);
        // Gate：解析不到流水号
        if (batchSns.isEmpty()) {
            return 0;
        }
        List<YbInpatientFeeUpload> uploaded =
            feeUploadQueryService.listUploadedByEncounter(encounterId, tenantId);
        Map<String, YbInpatientFeeUpload> uploadedBySn = indexByFeedetlSn(uploaded);
        // Pre：兄弟判定须看收费项下全部历史行（含已有回执的旧切片），不能只看当前 UPLOADED
        Map<Long, List<YbInpatientFeeUpload>> byChargeItem = new HashMap<>();
        for (String sn : batchSns) {
            YbInpatientFeeUpload row = uploadedBySn.get(sn);
            if (row == null || row.getChargeItemId() == null) {
                continue;
            }
            Long chargeItemId = row.getChargeItemId();
            // Pre：同一收费项只查一次
            if (byChargeItem.containsKey(chargeItemId)) {
                continue;
            }
            byChargeItem.put(
                chargeItemId,
                feeUploadQueryService.listByChargeItemId(chargeItemId, tenantId));
        }
        List<String> ghostSns = selectGhostFeedetlSns(batchSns, uploadedBySn, byChargeItem);
        // Gate：无幽灵行
        if (ghostSns.isEmpty()) {
            log.info(
                "CHS 2303 medfee-mismatch heal: no ghost feedetl encounterId={} batchSize={}",
                encounterId,
                batchSns.size());
            return 0;
        }
        BigDecimal gap = null;
        if (mismatchEx != null) {
            MedfeeMismatchAmounts amounts = parseMismatchAmounts(mismatchEx.getMessage());
            if (amounts != null) {
                gap = amounts.gapWhenDetailLess();
            }
        }
        List<String> toRevoke = pickRevokeFeedetlSns(ghostSns, uploadedBySn, gap);
        int revoked = feeUploadDomainService.markRevokedUploadedByFeedetlSns(toRevoke, tenantId);
        log.info(
            "CHS 2303 medfee-mismatch heal: encounterId={} ghost={} revoke={} gap={}",
            encounterId,
            ghostSns.size(),
            revoked,
            gap);
        return revoked;
    }

    /**
     * 从 2303 错误文案解析明细总额与医疗费总额。
     *
     * @param errMsg 错误原文
     * @return 对偶金额；解析失败 null
     */
    static MedfeeMismatchAmounts parseMismatchAmounts(String errMsg) {
        // Gate：空文案
        if (isEmpty(errMsg)) {
            return null;
        }
        Matcher detailMatcher = DETAIL_AMT_IN_ERR.matcher(errMsg);
        Matcher medfeeMatcher = MEDFEE_AMT_IN_ERR.matcher(errMsg);
        // Gate：缺任一侧数字
        if (!detailMatcher.find() || !medfeeMatcher.find()) {
            return null;
        }
        try {
            BigDecimal detail = new BigDecimal(detailMatcher.group(1));
            BigDecimal medfee = new BigDecimal(medfeeMatcher.group(1));
            return new MedfeeMismatchAmounts(detail, medfee);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 从失败 2301 批中筛幽灵流水：本地 UPLOADED、无平台回执、同收费项无已回执兄弟。
     *
     * @param batchSns       失败批 feedetl_sn
     * @param uploadedBySn   当前 UPLOADED 索引
     * @param byChargeItem   收费项 → 全部上传行（含历史回执）
     * @return 幽灵流水号（保序）
     */
    static List<String> selectGhostFeedetlSns(
            List<String> batchSns,
            Map<String, YbInpatientFeeUpload> uploadedBySn,
            Map<Long, List<YbInpatientFeeUpload>> byChargeItem) {
        // Gate：空批
        if (batchSns == null || batchSns.isEmpty()) {
            return List.of();
        }
        List<String> ghosts = new ArrayList<>();
        for (String sn : batchSns) {
            if (isEmpty(sn)) {
                continue;
            }
            // Gate：无索引则无法判定
            if (uploadedBySn == null) {
                continue;
            }
            YbInpatientFeeUpload row = uploadedBySn.get(sn.trim());
            // Gate：本地已非 UPLOADED（或根本没有）→ 不是幽灵假成功
            if (row == null) {
                continue;
            }
            // Pre：已有平台回执 → 真上传成功，禁止撤销
            if (hasPlatformAck(row)) {
                continue;
            }
            // Pre：同收费项兄弟已有回执 → 本流水多半是撞主键的旧切片，平台已有，保留本地 UPLOADED
            if (hasAckedSibling(row, byChargeItem)) {
                continue;
            }
            ghosts.add(sn.trim());
        }
        return ghosts;
    }

    /**
     * 在幽灵流水中挑选待撤销集合：差额可精确匹配则只撤匹配子集，否则撤全部幽灵。
     *
     * @param ghostSns     幽灵流水
     * @param uploadedBySn 金额来源
     * @param gap          2303 差额；空则撤全部幽灵
     * @return 待撤销流水号
     */
    static List<String> pickRevokeFeedetlSns(
            List<String> ghostSns,
            Map<String, YbInpatientFeeUpload> uploadedBySn,
            BigDecimal gap) {
        // Gate：无幽灵
        if (ghostSns == null || ghostSns.isEmpty()) {
            return List.of();
        }
        // Gate：无金额索引则无法精确匹配，保守撤全部幽灵
        if (uploadedBySn == null || uploadedBySn.isEmpty()) {
            return new ArrayList<>(ghostSns);
        }
        // Pre：无差额或非正 → 保守撤全部幽灵（仍比整批失败报文小）
        if (gap == null || gap.signum() <= 0) {
            return new ArrayList<>(ghostSns);
        }
        Map<String, BigDecimal> amtBySn = new HashMap<>();
        BigDecimal ghostSum = BigDecimal.ZERO;
        for (String sn : ghostSns) {
            YbInpatientFeeUpload row = uploadedBySn.get(sn);
            BigDecimal amt = BigDecimal.ZERO;
            if (row != null && row.getDetItemFeeSumamt() != null) {
                amt = MonetaryAmountSupport.scaleSettle(row.getDetItemFeeSumamt());
            }
            amtBySn.put(sn, amt);
            ghostSum = ghostSum.add(amt);
        }
        // Pre：幽灵合计恰等于差额 → 整组撤销
        if (ghostSum.compareTo(gap) == 0) {
            return new ArrayList<>(ghostSns);
        }
        List<String> exact = pickExactSubsetByGap(ghostSns, amtBySn, gap);
        // Asm：精确子集命中则最小撤销；否则撤全部幽灵兜底
        if (!exact.isEmpty()) {
            return exact;
        }
        return new ArrayList<>(ghostSns);
    }

    /**
     * 0-1 背包精确子集（金额按分），n≤100 可接受。
     *
     * @param sns    候选流水
     * @param amtBySn 金额
     * @param gap    目标差额
     * @return 命中子集；无则空列表
     */
    static List<String> pickExactSubsetByGap(
            List<String> sns,
            Map<String, BigDecimal> amtBySn,
            BigDecimal gap) {
        // Gate：参数不全
        if (sns == null || sns.isEmpty() || gap == null || gap.signum() <= 0) {
            return List.of();
        }
        int targetCents = toCents(gap);
        // Gate：目标非正分
        if (targetCents <= 0) {
            return List.of();
        }
        int n = sns.size();
        // Pre：目标过大则放弃精确（防止 DP 膨胀）；改由调用方撤全部幽灵
        if (targetCents > 2_000_000 || n > 120) {
            return List.of();
        }
        int[] cents = new int[n];
        for (int i = 0; i < n; i++) {
            BigDecimal amt = amtBySn.get(sns.get(i));
            cents[i] = toCents(amt);
        }
        // prev[s] = 达到 s 分时选用的下标；-1 不可达；用 parent 回溯
        int[] prevItem = new int[targetCents + 1];
        int[] prevSum = new int[targetCents + 1];
        boolean[] reachable = new boolean[targetCents + 1];
        reachable[0] = true;
        prevItem[0] = -1;
        for (int i = 0; i < n; i++) {
            int c = cents[i];
            // Gate：非正金额不参与精确匹配
            if (c <= 0) {
                continue;
            }
            for (int s = targetCents; s >= c; s--) {
                // Pre：已可达则保留先到路径；否则由 s-c 扩展
                if (reachable[s] || !reachable[s - c]) {
                    continue;
                }
                reachable[s] = true;
                prevItem[s] = i;
                prevSum[s] = s - c;
            }
        }
        // Gate：不可达
        if (!reachable[targetCents]) {
            return List.of();
        }
        LinkedHashSet<String> picked = new LinkedHashSet<>();
        int cur = targetCents;
        while (cur > 0) {
            int i = prevItem[cur];
            // Gate：链断裂
            if (i < 0) {
                return List.of();
            }
            picked.add(sns.get(i));
            cur = prevSum[cur];
        }
        return new ArrayList<>(picked);
    }

    /**
     * 从 2301 请求 JSON 提取全部 feedetl_sn（保序去重）。
     *
     * @param requestJson 请求原文
     * @return 流水号列表；无则空列表
     */
    static List<String> extractFeedetlSns(String requestJson) {
        // Gate：空报文
        if (isEmpty(requestJson)) {
            return List.of();
        }
        LinkedHashSet<String> set = new LinkedHashSet<>();
        Matcher matcher = FEEDTL_SN_IN_REQUEST.matcher(requestJson);
        while (matcher.find()) {
            String sn = matcher.group(1);
            if (isNotEmpty(sn)) {
                set.add(sn.trim());
            }
        }
        if (set.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(set);
    }

    /**
     * 是否为 2301 重复主键失败日志。
     *
     * @param invokeLog 调用日志
     * @return 命中 feeListDBO_41 / 重复主键文案时 true
     */
    private static boolean isDuplicateKeyFailed2301(YbInvokeLog invokeLog) {
        // Gate：空日志
        if (invokeLog == null) {
            return false;
        }
        String err = invokeLog.getErrMsg();
        // Gate：成功或无错误文案
        if (isEmpty(err)) {
            return false;
        }
        if (err.contains("feeListDBO_41")) {
            return true;
        }
        return err.contains("请勿插入重复的主键");
    }

    /**
     * 上传行是否已带平台回执 JSON。
     *
     * @param row 上传行
     * @return 有回执 true
     */
    private static boolean hasPlatformAck(YbInpatientFeeUpload row) {
        return row != null && isNotEmpty(row.getPlatformResultJson());
    }

    /**
     * 同收费项是否存在「其他流水号且已有平台回执」的兄弟行。
     *
     * @param row          当前行
     * @param byChargeItem 收费项分组
     * @return 有已回执兄弟 true
     */
    private static boolean hasAckedSibling(
            YbInpatientFeeUpload row,
            Map<Long, List<YbInpatientFeeUpload>> byChargeItem) {
        // Gate：无法判断
        if (row == null || row.getChargeItemId() == null || byChargeItem == null) {
            return false;
        }
        List<YbInpatientFeeUpload> siblings = byChargeItem.get(row.getChargeItemId());
        if (siblings == null || siblings.isEmpty()) {
            return false;
        }
        String selfSn = "";
        if (row.getFeedetlSn() != null) {
            selfSn = row.getFeedetlSn().trim();
        }
        for (YbInpatientFeeUpload other : siblings) {
            if (other == null || isEmpty(other.getFeedetlSn())) {
                continue;
            }
            // Pre：跳过自身
            if (selfSn.equals(other.getFeedetlSn().trim())) {
                continue;
            }
            // Asm：兄弟已有回执 → 当前流水更像撞主键的旧切片
            if (hasPlatformAck(other)) {
                return true;
            }
        }
        return false;
    }

    /**
     * UPLOADED 行按 feedetl_sn 建索引。
     *
     * @param rows 上传行
     * @return sn → 行
     */
    private static Map<String, YbInpatientFeeUpload> indexByFeedetlSn(List<YbInpatientFeeUpload> rows) {
        Map<String, YbInpatientFeeUpload> map = new HashMap<>();
        if (rows == null) {
            return map;
        }
        for (YbInpatientFeeUpload row : rows) {
            if (row == null || isEmpty(row.getFeedetlSn())) {
                continue;
            }
            map.put(row.getFeedetlSn().trim(), row);
        }
        return map;
    }

    /**
     * 金额转分（四舍五入到分）。
     *
     * @param amt 金额
     * @return 分
     */
    private static int toCents(BigDecimal amt) {
        if (amt == null) {
            return 0;
        }
        // Pre：先落结算 2 位再取分，避免 6 位中间量截断
        return MonetaryAmountSupport.scaleSettle(amt).movePointRight(2).intValue();
    }
}
