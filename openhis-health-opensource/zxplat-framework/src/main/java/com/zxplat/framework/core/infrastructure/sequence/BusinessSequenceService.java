/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.core.infrastructure.sequence;

import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.DateUtils;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

/**
 * 业务序号服务：基于数据库记录每个实体的序号，替代 Redis 序号。
 *
 * <p>支持多租户：当存在当前租户上下文时，序号按租户隔离（每个租户独立递增）；宿主用户或
 * 无租户上下文时使用全局序号。内部通过将 key 解析为 {@code tenantId:key} 实现，无需改表结构。
 *
 * @author OpenHIS Contributors
 */
@Service
public class BusinessSequenceService {

    private static final Logger log = LoggerFactory.getLogger(BusinessSequenceService.class);

    private static final String FORMAT_SEQ_PREFIX = "%s%0";
    private static final String FORMAT_SEQ_SUFFIX = "d";
    private static final String FORMAT_SEQ_PREFIX_DAY = "%s%s%0";
    private static final int DEFAULT_SUFFIX_LENGTH = 8;
    private static final int DEFAULT_SUFFIX_LENGTH_DAY = 4;

    private final JdbcTemplate jdbcTemplate;

    public BusinessSequenceService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 解析带租户的序号键：有当前租户时返回 {@code tenantId:key}，否则返回原 key。
     *
     * @param key 业务序号键
     * @return 含租户前缀或不含的有效键
     */
    private String resolveKey(String key) {
        Long tenantId = TenantUtils.getCurrentTenantId();
        // 有租户上下文时按租户隔离序号键
        if (tenantId != null) {
            return tenantId + ":" + key;
        }
        return key;
    }

    /**
     * 确保序号当前值至少为 {@code minValue}（不小于既有最大值时抬升；已更高则保持）。
     *
     * <p>用于主数据导入前对齐：库内已有 bus_no 后缀大于 {@code zxplat_sequence.current_value} 时，
     * 避免下一次 {@link #getSeq} 撞号。</p>
     *
     * @param key      序号键（租户前缀由框架自动加上）
     * @param minValue 下限（含）；≤0 时不改动并返回当前值（无行则为 0）
     * @return 对齐后的当前值
     */
    public long ensureAtLeast(String key, long minValue) {
        String effectiveKey = resolveKey(key);
        if (minValue <= 0) {
            return readCurrentValue(effectiveKey);
        }
        String sql =
                "INSERT INTO zxplat_sequence (seq_key, current_value, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP) "
                        + "ON CONFLICT (seq_key) DO UPDATE SET "
                        + "current_value = GREATEST(zxplat_sequence.current_value, EXCLUDED.current_value), "
                        + "updated_at = CURRENT_TIMESTAMP "
                        + "RETURNING current_value";
        Long result =
                jdbcTemplate.execute(
                        (Connection conn) -> {
                            PreparedStatement ps = conn.prepareStatement(sql);
                            ps.setString(1, effectiveKey);
                            ps.setLong(2, minValue);
                            ps.execute();
                            ResultSet rs = ps.getResultSet();
                            if (rs != null && rs.next()) {
                                return rs.getLong(1);
                            }
                            throw new BusinessException("SEQUENCE_ERROR", "序号对齐失败");
                        });
        if (result == null) {
            return 0L;
        }
        return result;
    }

    /**
     * 将序号对齐到目标最大后缀：当前值更高时强制回落，否则仅抬升。
     *
     * <p>{@link #ensureAtLeast} 只会抬升。诊疗目录在 MAX 时排除产品写死内置 {@code bus_no} 后，
     * 若 {@code zxplat_sequence} 仍被内置三项顶高，必须强制回落到排除后的 MAX，
     * 否则日常新增会继续从 {@code AD99…} 起号（见 BR-ACTDEF-012）。</p>
     *
     * @param key       序号键（租户前缀由框架自动加上）
     * @param targetMax 排除写死内置项后的库内最大后缀；无行时可 ≤0（回落为 0）
     * @return 对齐后的当前值
     */
    public long reconcileToMax(String key, long targetMax) {
        String effectiveKey = resolveKey(key);
        long safeMax = 0L;
        if (targetMax > 0L) {
            safeMax = targetMax;
        }
        long current = readCurrentValue(effectiveKey);
        // 当前值高于排除内置后的 MAX：强制回落，避免内置三项把日常采番顶进 AD99…
        if (current > safeMax) {
            return forceSetCurrentValue(effectiveKey, safeMax);
        }
        // 无普通业务后缀可对齐时保持现状
        if (safeMax <= 0L) {
            return current;
        }
        return ensureAtLeast(key, safeMax);
    }

    /**
     * 强制写入序号当前值（可下调），用于排除写死内置项后的虚高回落。
     *
     * @param effectiveKey 已含租户前缀的序号键
     * @param value        目标当前值（≥0）
     * @return 写入后的当前值
     */
    private long forceSetCurrentValue(String effectiveKey, long value) {
        // 负值按 0 落库；先算成 effectively final 再进 lambda
        final long safeValue;
        if (value > 0L) {
            safeValue = value;
        } else {
            safeValue = 0L;
        }
        String sql =
                "INSERT INTO zxplat_sequence (seq_key, current_value, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP) "
                        + "ON CONFLICT (seq_key) DO UPDATE SET "
                        + "current_value = EXCLUDED.current_value, "
                        + "updated_at = CURRENT_TIMESTAMP "
                        + "RETURNING current_value";
        Long result =
                jdbcTemplate.execute(
                        (Connection conn) -> {
                            PreparedStatement ps = conn.prepareStatement(sql);
                            ps.setString(1, effectiveKey);
                            ps.setLong(2, safeValue);
                            ps.execute();
                            ResultSet rs = ps.getResultSet();
                            if (rs != null && rs.next()) {
                                return rs.getLong(1);
                            }
                            throw new BusinessException("SEQUENCE_ERROR", "序号强制回落失败");
                        });
        if (result == null) {
            return 0L;
        }
        return result;
    }

    /**
     * 读取序号当前值；无行时返回 0。
     *
     * @param effectiveKey 已含租户前缀的序号键
     * @return 当前值；无行则为 0
     */
    private long readCurrentValue(String effectiveKey) {
        Long value =
                jdbcTemplate.query(
                        "SELECT current_value FROM zxplat_sequence WHERE seq_key = ?",
                        rs -> {
                            if (!rs.next()) {
                                return null;
                            }
                            return rs.getLong(1);
                        },
                        effectiveKey);
        if (value == null) {
            return 0L;
        }
        return value;
    }

    /**
     * 原子递增并返回新值（数据库实现）。key 会按当前租户自动隔离。
     *
     * @param key   序号键（业务前缀或 prefix:date，租户前缀由框架自动加上）
     * @param delta 递增量
     * @return 递增后的当前值
     */

    public long nextValue(String key, long delta) {
        if (delta <= 0) {
            throw new IllegalArgumentException("递增量必须大于 0");
        }
        String effectiveKey = resolveKey(key);
        String sql =
                "INSERT INTO zxplat_sequence (seq_key, current_value, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP) "
                        + "ON CONFLICT (seq_key) DO UPDATE SET current_value = zxplat_sequence.current_value + EXCLUDED.current_value, updated_at = CURRENT_TIMESTAMP "
                        + "RETURNING current_value";
        Long result =
                jdbcTemplate.execute(
                        (Connection conn) -> {
                            PreparedStatement ps = conn.prepareStatement(sql);
                            ps.setString(1, effectiveKey);
                            ps.setLong(2, delta);
                            ps.execute();
                            ResultSet rs = ps.getResultSet();
                            if (rs != null && rs.next()) {
                                return rs.getLong(1);
                            }
                            throw new BusinessException("SEQUENCE_ERROR", "序号生成失败");
                        });
        if (result != null && result >= Integer.MAX_VALUE) {
            log.error("序号已达上限: key={}", effectiveKey);
            throw new BusinessException("SEQUENCE_ERROR", "序号已达上限");
        }
        if (result == null) {
            return 0L;
        }
        return result;
    }

    /**
     * 获取下一个序号（单个）。
     *
     * @param key 序号键
     * @return 下一个序号值
     */
    public int getSeqNo(String key) {
        return (int) nextValue(key, 1);
    }

    /**
     * 获取下一段序号（批量），返回 [start, start+1, ..., end]。
     *
     * @param key   序号键
     * @param count 数量
     * @return 序号列表
     */
    public List<Integer> getSeqNo(String key, int count) {
        if (count <= 0) {
            return new ArrayList<>();
        }
        long seqEnd = nextValue(key, count);
        List<Integer> list = new ArrayList<>(count);
        long start = seqEnd - count + 1;
        for (long i = start; i <= seqEnd; i++) {
            list.add((int) i);
        }
        return list;
    }

    /**
     * 获取带前缀的编号（如 ORDER00000001）。
     *
     * @param prefix 编号前缀
     * @return 编号
     */
    public String getSeq(String prefix) {
        return getSeq(prefix, DEFAULT_SUFFIX_LENGTH);
    }

    /**
     * 获取带前缀的编号，指定序号位数。
     *
     * @param prefix    编号前缀
     * @param seqLength 序号位数（去前缀后）
     * @return 编号
     */
    public String getSeq(String prefix, int seqLength) {
        int seq = getSeqNo(prefix);
        return String.format(FORMAT_SEQ_PREFIX + seqLength + FORMAT_SEQ_SUFFIX, prefix, seq);
    }

    /**
     * 批量获取带前缀的编号。
     *
     * @param prefix    编号前缀
     * @param seqLength 序号位数
     * @param count     数量
     * @return 编号列表
     */
    public List<String> getSeq(String prefix, int seqLength, int count) {
        if (count <= 0) {
            return new ArrayList<>();
        }
        List<Integer> seqNos = getSeqNo(prefix, count);
        List<String> result = new ArrayList<>(seqNos.size());
        for (Integer seq : seqNos) {
            result.add(
                    String.format(FORMAT_SEQ_PREFIX + seqLength + FORMAT_SEQ_SUFFIX, prefix, seq));
        }
        return result;
    }

    /**
     * 按天重置的序号：当天第一个编号（如 ORDER202501300001）。
     *
     * @param prefix 编号前缀
     * @return 编号
     */
    public String getSeqByDay(String prefix) {
        return getSeqByDay(prefix, DEFAULT_SUFFIX_LENGTH_DAY);
    }

    /**
     * 按天重置的序号，指定序号位数。
     *
     * @param prefix    编号前缀
     * @param seqLength 序号位数
     * @return 编号
     */
    public String getSeqByDay(String prefix, int seqLength) {
        String today = DateUtils.today();
        int seq = getSeqNo(prefix + ":" + today);
        return String.format(
                FORMAT_SEQ_PREFIX_DAY + seqLength + FORMAT_SEQ_SUFFIX, prefix, today, seq);
    }

    /**
     * 按天批量获取编号。
     *
     * @param prefix    编号前缀
     * @param seqLength 序号位数
     * @param count     数量
     * @return 编号列表
     */
    public List<String> getSeqByDay(String prefix, int seqLength, int count) {
        if (count <= 0) {
            return new ArrayList<>();
        }
        String today = DateUtils.today();
        List<Integer> seqNos = getSeqNo(prefix + ":" + today, count);
        List<String> result = new ArrayList<>(seqNos.size());
        for (Integer seq : seqNos) {
            result.add(
                    String.format(
                            FORMAT_SEQ_PREFIX_DAY + seqLength + FORMAT_SEQ_SUFFIX,
                            prefix,
                            today,
                            seq));
        }
        return result;
    }

    /**
     * 按天获取下一个序号（单个）。
     *
     * @param prefix 编号前缀
     * @return 序号
     */
    public int getSeqNoByDay(String prefix) {
        return getSeqNo(prefix + ":" + DateUtils.today());
    }

    /**
     * 按天批量获取序号。
     *
     * @param prefix 编号前缀
     * @param count  数量
     * @return 序号列表
     */
    public List<Integer> getSeqNoByDay(String prefix, int count) {
        return getSeqNo(prefix + ":" + DateUtils.today(), count);
    }

    /**
     * 格式化字符串：基串 + 数字部分（固定位数），如 base.0001。
     *
     * @param baseStr   基础字符串
     * @param num       数字部分
     * @param numDigits 数字位数
     * @return 格式化后的字符串
     */
    public static String formatString(String baseStr, long num, int numDigits) {
        String formatPattern = "%s.%0" + numDigits + "d";
        return String.format(formatPattern, baseStr, num);
    }
}
