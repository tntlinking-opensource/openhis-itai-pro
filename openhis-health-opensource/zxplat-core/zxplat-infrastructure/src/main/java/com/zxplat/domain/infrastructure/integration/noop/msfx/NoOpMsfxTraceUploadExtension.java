/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.noop.msfx;

import com.zxplat.domain.infrastructure.integration.msfx.MsfxTraceUploadExtension;

/**
 * 未装配码上放心 Module 时的默认 {@link MsfxTraceUploadExtension}。
 *
 * <p>{@link MsfxTraceUploadExtension#isEnabled()} 为 false；进货/发退药主流程不受影响。</p>
 */
public final class NoOpMsfxTraceUploadExtension implements MsfxTraceUploadExtension {
}
