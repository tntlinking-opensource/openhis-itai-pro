/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.core.domain;

/**
 * 标记实体不写入通用审计表（{@code zxplat_audit_logs}）。
 *
 * <p>适用：</p>
 * <ul>
 *   <li>已有专用审计/流水表（如 {@code SecurityLog}→{@code zxplat_security_logs}、
 *       {@code PrtPrintEventLog}→{@code prt_print_event_log}）；</li>
 *   <li>高频业务明细行：每次 CUD 整实体 JSON 进审计会与业务抢连接池，业务高峰可拖垮整站，
 *       业务真源仍在本表，不依赖通用审计表做追溯。</li>
 * </ul>
 */
public interface IExcludeFromAudit {
}
