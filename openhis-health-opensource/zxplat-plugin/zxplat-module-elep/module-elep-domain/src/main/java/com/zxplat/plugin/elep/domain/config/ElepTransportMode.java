/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.config;

/**
 * 电子处方出站运输模式（省市差异落在契约，不拆 Module）。
 * <ul>
 *   <li>{@link #REST}：直连地方电子处方中心（如吉林 {@code /epc/api + /fixmedins/*}）</li>
 *   <li>{@link #FSI}：HSE 报文作为医保 FSI {@code input}（如内蒙古 uif-hsaf + Ld*）</li>
 * </ul>
 */
public enum ElepTransportMode {

    REST,
    FSI;

    /**
     * 解析契约 {@code transport} 字符串；空白或未知值回退 {@link #REST}。
     */
    public static ElepTransportMode fromConfig(String raw) {
        if (raw == null || raw.isBlank()) {
            return REST;
        }
        String v = raw.trim();
        if ("fsi".equalsIgnoreCase(v)) {
            return FSI;
        }
        return REST;
    }
}
