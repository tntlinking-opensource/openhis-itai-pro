/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.noop.emr;

import com.zxplat.domain.infrastructure.integration.emr.EmrChsUploadAssembleExtension;

/**
 * 未装配 EMR Module 时的默认 {@link EmrChsUploadAssembleExtension}（{@code isEnabled()=false}）。
 */
public final class NoOpEmrChsUploadAssembleExtension implements EmrChsUploadAssembleExtension {
}
