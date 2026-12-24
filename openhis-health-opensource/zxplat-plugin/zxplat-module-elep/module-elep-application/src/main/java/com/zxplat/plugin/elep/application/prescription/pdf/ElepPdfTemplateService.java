/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.prescription.pdf;

import com.zxplat.framework.core.application.exception.BusinessException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;

/**
 * 处方 PDF 文件读写（绘制见 {@link ElepPdfDrawService}）。
 */
public final class ElepPdfTemplateService {

    private ElepPdfTemplateService() {
    }

    public static String readPdfBase64(String filePath) {
        File file = new File(filePath);
        if (!file.exists() || !file.isFile() || !file.getName().toLowerCase().endsWith(".pdf")) {
            return null;
        }
        try (FileInputStream fis = new FileInputStream(file)) {
            return Base64.getEncoder().encodeToString(fis.readAllBytes());
        } catch (IOException e) {
            return null;
        }
    }

    public static void writeSignedPdf(String rxFileBase64, String filePath) {
        if (rxFileBase64 == null || rxFileBase64.isBlank()) {
            throw new BusinessException("ELEP_PDF_EMPTY", "签名后 rxFile 为空");
        }
        try {
            byte[] pdfBytes = Base64.getDecoder().decode(rxFileBase64);
            Path parent = Paths.get(filePath).getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (FileOutputStream fos = new FileOutputStream(filePath)) {
                fos.write(pdfBytes);
            }
        } catch (Exception e) {
            throw new BusinessException("ELEP_PDF_WRITE_FAILED", "写入签名 PDF 失败: " + e.getMessage());
        }
    }
}
