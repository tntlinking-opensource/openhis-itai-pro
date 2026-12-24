/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inpatient.support;

import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import com.zxplat.plugin.chs.domain.inpatient.command.IpPreSettleCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleContext;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 住院预结算/分批上传会话内 {@link IpSettleContext} 短缓存。
 *
 * <p>键含<strong>账单内容指纹</strong>（收费项 id + 金额 + 数量 + 状态 + updatedAt），
 * 改价/冲销后指纹变 → 自然 miss，避免只按 id 复用旧金额。同一指纹被命中时续期，
 * 分批 2301 与随后 2303 在费用未变时复用套餐展开/目录对照；空闲满 3 分钟仍丢弃。</p>
 */
@Component
public class IpSettleContextUploadSessionCache {

    /** 同一指纹空闲超过该时间则丢弃。命中会续期，进行中的分批上传不会被截断。 */
    private static final long TTL_MS = 3L * 60L * 1000L;

    /** 条目上限，防止异常会话堆积。 */
    private static final int MAX_ENTRIES = 256;

    private final ConcurrentHashMap<String, CacheEntry> entries = new ConcurrentHashMap<>();

    /**
     * 按命令元数据 + 账单内容指纹取缓存；未命中则 {@code loader} 装载并写入。
     *
     * <p>缓存键<strong>不含</strong> {@code paymentDraftId}：分批 2301 与 2303 共槽；
     * 返回前按命令覆盖草稿主键。命中后续期 {@link #TTL_MS}，指纹不同的键不会被续上。</p>
     *
     * @param command               预结算/上传批命令
     * @param chargeBillFingerprint {@link #fingerprintChargeItems}；空则不缓存
     * @param loader                未命中时的装载（应已持有同批收费项）
     * @return 草稿主键已与命令对齐的上下文
     */
    public IpSettleContext getOrCompute(
            IpPreSettleCommand command,
            String chargeBillFingerprint,
            Supplier<IpSettleContext> loader) {
        // Gate：无命令无法缓存
        if (command == null) {
            throw new IllegalArgumentException("IpPreSettleCommand required for settle context cache");
        }
        // Gate：无装载函数
        if (loader == null) {
            throw new IllegalArgumentException("loader required for settle context cache");
        }
        String cacheKey = this.buildCacheKey(command, chargeBillFingerprint);
        long nowMs = System.currentTimeMillis();
        // Pre：命中且未过期 → 复用 enrich，再按命令盖草稿主键
        if (cacheKey != null) {
            CacheEntry hit = this.entries.get(cacheKey);
            if (hit != null && hit.expireAtMs > nowMs && hit.context != null) {
                // Pre：同一指纹仍在用 → 从本次命中再记 3 分钟。改价/冲销是另一键，续不到旧金额
                CacheEntry renewed = new CacheEntry(hit.context(), nowMs + TTL_MS);
                this.entries.replace(cacheKey, hit, renewed);
                return this.withPaymentDraftId(hit.context(), command.getPaymentDraftId());
            }
        }
        // Cmd：未命中 → 装载并写入
        IpSettleContext loaded = loader.get();
        if (loaded != null && cacheKey != null) {
            this.entries.put(cacheKey, new CacheEntry(loaded, nowMs + TTL_MS));
            this.evictExpiredAndCap(nowMs);
        }
        return this.withPaymentDraftId(loaded, command.getPaymentDraftId());
    }

    /**
     * 由已装载收费项生成账单内容指纹（改价/冲销必变）。
     *
     * @param chargeItems 本批收费项；可空
     * @return 非空指纹；无行时 {@code empty}
     */
    public static String fingerprintChargeItems(List<ChargeItem> chargeItems) {
        // Gate：无行
        if (chargeItems == null || chargeItems.isEmpty()) {
            return "empty";
        }
        List<ChargeItem> sorted = new ArrayList<>(chargeItems.size());
        for (ChargeItem item : chargeItems) {
            // 跳过空实体
            if (item != null && item.getId() != null) {
                sorted.add(item);
            }
        }
        sorted.sort(Comparator.comparing(ChargeItem::getId));
        StringBuilder fp = new StringBuilder(sorted.size() * 48);
        for (int i = 0; i < sorted.size(); i++) {
            // Asm：多行用分号分隔
            if (i > 0) {
                fp.append(';');
            }
            ChargeItem item = sorted.get(i);
            fp.append(item.getId()).append(':');
            fp.append(decimalToken(item.getTotalPrice())).append(':');
            fp.append(decimalToken(item.getQuantityValue())).append(':');
            String status = item.getStatusEnum();
            if (status == null) {
                fp.append('-');
            } else {
                fp.append(status.trim());
            }
            fp.append(':');
            fp.append(updatedAtEpochMs(item.getUpdatedAt()));
            fp.append(':');
            if (Boolean.TRUE.equals(item.getIsDeleted())) {
                fp.append('1');
            } else {
                fp.append('0');
            }
        }
        return fp.toString();
    }

    /**
     * 使指定就诊下全部会话缓存失效。
     *
     * @param encounterId 就诊主键；空则忽略
     * @param tenantId    租户；空则用当前租户
     */
    public void invalidateByEncounter(Long encounterId, Long tenantId) {
        // Gate：无就诊无法定位前缀
        if (encounterId == null) {
            return;
        }
        Long resolvedTenantId = tenantId;
        if (resolvedTenantId == null) {
            resolvedTenantId = TenantUtils.getCurrentTenantId();
        }
        String prefix = String.valueOf(resolvedTenantId) + "|" + encounterId + "|";
        Iterator<Map.Entry<String, CacheEntry>> iterator = this.entries.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, CacheEntry> entry = iterator.next();
            // 删掉该就诊前缀下全部键
            if (entry.getKey() != null && entry.getKey().startsWith(prefix)) {
                iterator.remove();
            }
        }
    }

    /**
     * 组装缓存键：租户|就诊|模式|险种|卡试算|账单内容指纹。
     *
     * @param command               预结算命令
     * @param chargeBillFingerprint 账单内容指纹；空则不缓存
     * @return 缓存键；缺就诊或指纹时 null
     */
    private String buildCacheKey(IpPreSettleCommand command, String chargeBillFingerprint) {
        // Gate：缺就诊或指纹不缓存
        if (command.getEncounterId() == null) {
            return null;
        }
        if (chargeBillFingerprint == null || chargeBillFingerprint.isBlank()) {
            return null;
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        StringBuilder key = new StringBuilder(256);
        key.append(tenantId).append('|').append(command.getEncounterId()).append('|');
        key.append(nullToEmpty(command.getSettleMode())).append('|');
        key.append(nullToEmpty(command.getInsutype())).append('|');
        key.append(nullToEmpty(command.getMedType())).append('|');
        if (Boolean.TRUE.equals(command.getCardlessTrial())) {
            key.append('1');
        } else {
            key.append('0');
        }
        key.append('|').append(chargeBillFingerprint.trim());
        return key.toString();
    }

    /**
     * 返回与命令草稿主键对齐的上下文；主键不同时浅拷贝再改。
     *
     * @param source         缓存或新装载的上下文；可空
     * @param paymentDraftId 命令侧支付草稿主键；可空
     * @return 草稿已对齐的上下文
     */
    private IpSettleContext withPaymentDraftId(IpSettleContext source, Long paymentDraftId) {
        // Gate：无上下文
        if (source == null) {
            return null;
        }
        Long sourceDraftId = source.getPaymentDraftId();
        // Gate：草稿已一致 → 直接复用
        if (paymentDraftId == null) {
            if (sourceDraftId == null) {
                return source;
            }
        } else if (paymentDraftId.equals(sourceDraftId)) {
            return source;
        }
        // Asm：浅拷贝后只改草稿主键
        IpSettleContext copy = new IpSettleContext();
        BeanUtils.copyProperties(source, copy);
        copy.setPaymentDraftId(paymentDraftId);
        return copy;
    }

    /**
     * 清理过期条目；超上限时删最早过期的一批。
     *
     * @param nowMs 当前毫秒
     */
    private void evictExpiredAndCap(long nowMs) {
        Iterator<Map.Entry<String, CacheEntry>> iterator = this.entries.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, CacheEntry> entry = iterator.next();
            // 过期剔除
            if (entry.getValue() == null || entry.getValue().expireAtMs <= nowMs) {
                iterator.remove();
            }
        }
        // Gate：未超上限
        if (this.entries.size() <= MAX_ENTRIES) {
            return;
        }
        List<Map.Entry<String, CacheEntry>> snapshot = new ArrayList<>(this.entries.entrySet());
        snapshot.sort(this::compareCacheEntryExpireAt);
        int removeCount = this.entries.size() - MAX_ENTRIES / 2;
        for (int i = 0; i < removeCount && i < snapshot.size(); i++) {
            this.entries.remove(snapshot.get(i).getKey());
        }
    }

    /**
     * 按过期时刻升序比较缓存条目。
     *
     * @param left  左条目
     * @param right 右条目
     * @return 比较结果
     */
    private int compareCacheEntryExpireAt(
            Map.Entry<String, CacheEntry> left,
            Map.Entry<String, CacheEntry> right) {
        long leftExpire = 0L;
        if (left.getValue() != null) {
            leftExpire = left.getValue().expireAtMs;
        }
        long rightExpire = 0L;
        if (right.getValue() != null) {
            rightExpire = right.getValue().expireAtMs;
        }
        return Long.compare(leftExpire, rightExpire);
    }

    /**
     * 金额/数量写入指纹的稳定字面量。
     *
     * @param value 可空
     * @return 非空 token
     */
    private static String decimalToken(BigDecimal value) {
        // Gate：空金额
        if (value == null) {
            return "-";
        }
        return value.stripTrailingZeros().toPlainString();
    }

    /**
     * updatedAt 转 epoch 毫秒；空为 0。
     *
     * @param updatedAt 可空
     * @return epoch ms
     */
    private static long updatedAtEpochMs(LocalDateTime updatedAt) {
        // Gate：无更新时间
        if (updatedAt == null) {
            return 0L;
        }
        return updatedAt.toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    /**
     * 空串归一。
     *
     * @param value 可空
     * @return 非 null
     */
    private static String nullToEmpty(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }

    /**
     * 缓存条目。
     *
     * @param context    结算上下文
     * @param expireAtMs 过期毫秒
     */
    private record CacheEntry(IpSettleContext context, long expireAtMs) {
    }
}
