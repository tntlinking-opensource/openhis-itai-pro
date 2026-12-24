/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.prescription.pdf;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPdfInput;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * 用 OpenPDF 直接绘制电子处方签（不依赖 PDF 模板）。
 *
 * <p>版式对齐互联网医院「普通处方笺」样例：机构编码 + 右上角类别框、医院名/笺名、
 * 患者信息行、Rp. 药品清单、签名与注意事项；保留医保追溯码二维码。</p>
 */
public final class ElepPdfDrawService {

    private static final float MARGIN_X = 40f;
    private static final float PAGE_W = PageSize.A4.getWidth();
    private static final float PAGE_H = PageSize.A4.getHeight();
    private static final float CONTENT_RIGHT = PAGE_W - MARGIN_X;

    /** 中文字体加载较慢，进程内缓存，避免每次 saveDraft 重新嵌入。 */
    private static volatile BaseFont cachedSong;
    private static volatile BaseFont cachedHei;

    private static final String[] NOTE_LINES = {
            "1. 请遵医嘱服药，处方当天有效，过期需重新确认。",
            "2. 取药时请核对药品名称、规格、数量。",
            "3. 如有疑问请及时联系开方医师或药师。"
    };

    private static final String DISCLAIMER =
            "医院开具的药品处方，建议患者在就诊后24小时内取药，并遵医嘱使用。如出现不良反应，请及时就医。";

    private ElepPdfDrawService() {
    }

    /** 饮片四列：显式 herbalLayout，或 rxTypeCode 为中药类别。 */
    private static boolean isHerbalLayout(ElepPdfInput dto) {
        if (dto == null) {
            return false;
        }
        if (Boolean.TRUE.equals(dto.getHerbalLayout())) {
            return true;
        }
        String type = dto.getRxTypeCode();
        if (type == null || type.isBlank()) {
            return false;
        }
        String t = type.trim();
        return "2".equals(t) || "4".equals(t) || "6".equals(t) || "9".equals(t);
    }

    /**
     * 绘制处方 PDF 到本地路径。
     *
     * @param outputPath       输出文件
     * @param hospitalSealPath 可选院章图片；空则程序绘制椭圆章
     * @param dto              填单数据
     */
    public static void drawPrescriptionPdf(String outputPath, String hospitalSealPath, ElepPdfInput dto) {
        if (dto == null) {
            throw new BusinessException("ELEP_PDF_INPUT_REQUIRED", "pdfInput 不能为空");
        }
        try {
            ensureParentDir(outputPath);
            Document document = new Document(PageSize.A4, MARGIN_X, MARGIN_X, 32f, 32f);
            PdfWriter writer = PdfWriter.getInstance(document, new FileOutputStream(outputPath));
            document.open();
            PdfContentByte cb = writer.getDirectContent();
            BaseFont song = resolveSongFont();
            BaseFont hei = resolveHeiFont(song);

            boolean herbal = isHerbalLayout(dto);
            float afterHeader = drawHeader(cb, song, hei, dto, herbal);
            float afterPatient = drawPatientBlock(cb, song, hei, dto, afterHeader);
            float afterMeds = herbal
                ? drawHerbalMedicationBlock(cb, song, hei, dto, afterPatient)
                : drawMedicationBlock(cb, song, hei, dto, afterPatient);
            drawSignatureBlock(cb, song, hei, dto, hospitalSealPath, afterMeds, herbal);

            document.close();
        } catch (IOException | DocumentException e) {
            throw new BusinessException("ELEP_PDF_DRAW_FAILED", "绘制处方 PDF 失败: " + e.getMessage());
        }
    }

    /** @return 页眉区下沿 Y（患者区顶线之上） */
    private static float drawHeader(
            PdfContentByte cb, BaseFont song, BaseFont hei, ElepPdfInput dto, boolean herbal)
            throws DocumentException {
        float top = PAGE_H - 36f;

        // 左上：医疗机构编码
        String orgCode = nullToEmpty(dto.getFixmedinsCode());
        drawText(cb, song, 9.5f, "医疗机构编码：" + orgCode, MARGIN_X, top);

        // 右上：普通 / 药品处方 方框（饮片为中药处方）
        float boxW = 64f;
        float boxH = 48f;
        float boxX = CONTENT_RIGHT - boxW;
        float boxY = top - boxH + 6f;
        cb.setColorStroke(Color.BLACK);
        cb.setLineWidth(1.15f);
        cb.rectangle(boxX, boxY, boxW, boxH);
        cb.stroke();
        String[] boxLines = herbal
            ? new String[]{"普通", "中药处方"}
            : resolveRxTypeBoxLines(dto.getRxTypeCode());
        drawCentered(cb, hei, 11.5f, boxLines[0], boxX + boxW / 2f, boxY + boxH / 2f + 8f);
        drawCentered(cb, hei, 11.5f, boxLines[1], boxX + boxW / 2f, boxY + boxH / 2f - 8f);

        // 追溯码二维码（有则放左上编码下方，不挡标题）；饮片自费笺通常无追溯码
        float titleCenterY = top - 42f;
        String trace = nullToEmpty(dto.getRxTraceCode());
        if (!trace.isBlank()) {
            Image qrImage = createQrImage(trace, 140);
            qrImage.scaleAbsolute(52f, 52f);
            qrImage.setAbsolutePosition(MARGIN_X, top - 78f);
            cb.addImage(qrImage);
            drawCentered(cb, song, 7.5f, "医保电子处方追溯码", MARGIN_X + 26f, top - 88f);
        }

        // 医院名 + 笺名
        String orgName = nullToEmpty(dto.getOrgName());
        if (orgName.isBlank()) {
            orgName = "定点医疗机构";
        }
        drawCentered(cb, hei, 18f, orgName, PAGE_W / 2f, titleCenterY);
        drawCentered(
            cb, hei, 14f, herbal ? "门诊饮片处方" : "普通处方笺", PAGE_W / 2f, titleCenterY - 24f);

        // 处方编号 / 开方日期
        float metaY = titleCenterY - 48f;
        drawText(cb, song, 10f, "处方编号：" + nullToEmpty(dto.getPrescriptionNo()), MARGIN_X, metaY);
        String dateText = "开方日期：" + formatPrscDateTime(dto);
        float dateW = stringWidth(song, 10f, dateText);
        drawText(cb, song, 10f, dateText, CONTENT_RIGHT - dateW, metaY);

        return metaY - 14f;
    }

    /** @return 患者信息区下沿 Y */
    private static float drawPatientBlock(
            PdfContentByte cb, BaseFont song, BaseFont hei, ElepPdfInput dto, float topY) {
        float lineTop = topY;
        strokeHLine(cb, MARGIN_X, CONTENT_RIGHT, lineTop, 1.1f);

        float y = lineTop - 18f;
        float col1 = MARGIN_X + 2f;
        float col2 = MARGIN_X + 175f;
        float col3 = MARGIN_X + 300f;

        String age = dto.getPatnAge() == null ? "" : dto.getPatnAge().stripTrailingZeros().toPlainString() + "岁";
        drawLabeled(cb, song, hei, 10.5f, "姓名：", nullToEmpty(dto.getPatnName()), col1, y);
        drawLabeled(cb, song, hei, 10.5f, "性别：", nullToEmpty(dto.getGender()), col2, y);
        drawLabeled(cb, song, hei, 10.5f, "年龄：", age, col3, y);

        y -= 18f;
        drawLabeled(cb, song, hei, 10.5f, "科别：", nullToEmpty(dto.getLocationName()), col1, y);
        drawLabeled(cb, song, hei, 10.5f, "电话：", nullToEmpty(dto.getPhone()), col2, y);
        drawLabeled(cb, song, hei, 10.5f, "身份证号码：", nullToEmpty(dto.getCertno()), col3, y);

        y -= 18f;
        String allergy = nullToEmpty(dto.getAllergyHistory());
        if (allergy.isBlank()) {
            allergy = "无";
        }
        drawLabeled(cb, song, hei, 10.5f, "过敏史：", allergy, col1, y);
        String feeType = nullToEmpty(dto.getHiFeesetlType()).trim();
        if (!feeType.isBlank()) {
            drawLabeled(cb, song, hei, 10.5f, "费别：", feeType, col2, y);
        }

        y -= 18f;
        drawLabeled(cb, song, hei, 10.5f, "诊断：", nullToEmpty(dto.getDiagName()), col1, y);

        float lineBottom = y - 12f;
        strokeHLine(cb, MARGIN_X, CONTENT_RIGHT, lineBottom, 1.1f);
        return lineBottom;
    }

    /** @return 药品区下沿 Y */
    private static float drawMedicationBlock(
            PdfContentByte cb, BaseFont song, BaseFont hei, ElepPdfInput dto, float infoBottom) {
        float y = infoBottom - 26f;
        drawText(cb, hei, 15f, "Rp.", MARGIN_X + 2f, y);
        y -= 24f;

        List<ElepPdfInput.MedDetail> meds = dto.getMedDetailList();
        int index = 1;
        if (meds != null) {
            for (ElepPdfInput.MedDetail med : meds) {
                if (med == null) {
                    continue;
                }
                String left = index + "、" + nullToEmpty(med.getMedName());
                String right = formatDrugSpecQty(med);
                drawText(cb, hei, 11f, left, MARGIN_X + 12f, y);
                if (!right.isBlank()) {
                    float rw = stringWidth(song, 10.5f, right);
                    drawText(cb, song, 10.5f, right, CONTENT_RIGHT - rw, y);
                }
                y -= 17f;
                drawText(cb, song, 10f, formatDrugUsageLine(med), MARGIN_X + 28f, y);
                y -= 22f;
                index++;
                if (y < 250f) {
                    break;
                }
            }
        }

        float dashY = Math.max(y - 6f, 240f);
        strokeDashedHLine(cb, MARGIN_X + 8f, CONTENT_RIGHT - 8f, dashY);
        drawCentered(cb, song, 9.5f, "注：以下空白", PAGE_W / 2f, dashY - 14f);
        return dashY - 22f;
    }

    /**
     * 中药饮片药品区：四列「药名 + 剂量单位」；方尾右对齐用法（付数/煎法/服法）。
     *
     * @return 药品区下沿 Y
     */
    private static float drawHerbalMedicationBlock(
            PdfContentByte cb, BaseFont song, BaseFont hei, ElepPdfInput dto, float infoBottom) {
        float y = infoBottom - 26f;
        drawText(cb, hei, 15f, "Rp.", MARGIN_X + 2f, y);
        y -= 22f;

        float left = MARGIN_X + 10f;
        float usableW = CONTENT_RIGHT - left;
        float colW = usableW / 4f;
        final float fontSize = 11f;
        final float rowGap = 20f;

        List<ElepPdfInput.MedDetail> meds = dto.getMedDetailList();
        int col = 0;
        if (meds != null) {
            for (ElepPdfInput.MedDetail med : meds) {
                if (med == null) {
                    continue;
                }
                String cell = formatHerbalCell(med);
                if (cell.isBlank()) {
                    continue;
                }
                float x = left + col * colW;
                drawText(cb, hei, fontSize, cell, x, y);
                String note = nullToEmpty(med.getMedWay()).trim();
                if (!note.isBlank()) {
                    // 特殊煎法脚注：贴药名右侧上标位
                    float noteX = x + stringWidth(hei, fontSize, cell) + 2f;
                    drawText(cb, song, 8f, "(" + note + ")", noteX, y + 6f);
                }
                col++;
                if (col >= 4) {
                    col = 0;
                    y -= rowGap;
                    if (y < 250f) {
                        break;
                    }
                }
            }
            if (col != 0) {
                y -= rowGap;
            }
        }

        String usage = nullToEmpty(dto.getTcmUsageText()).trim();
        if (!usage.isBlank() && y >= 250f) {
            y -= 4f;
            float uw = stringWidth(hei, 11f, usage);
            drawText(cb, hei, 11f, usage, CONTENT_RIGHT - uw, y);
            y -= 18f;
        }

        float dashY = Math.max(y - 6f, 240f);
        strokeDashedHLine(cb, MARGIN_X + 8f, CONTENT_RIGHT - 8f, dashY);
        drawCentered(cb, song, 9.5f, "注：以下空白", PAGE_W / 2f, dashY - 14f);
        return dashY - 22f;
    }

    /** 单味展示：药名 + 剂量 + 单位（如「北柴胡 1克」）。 */
    private static String formatHerbalCell(ElepPdfInput.MedDetail med) {
        String name = nullToEmpty(med.getMedName()).trim();
        if (name.isBlank()) {
            return "";
        }
        String cnt = nullToEmpty(med.getDrugCnt()).trim();
        String unit = nullToEmpty(med.getDrugDosunt()).trim();
        if (cnt.isBlank()) {
            return name;
        }
        return unit.isBlank() ? name + " " + cnt : name + " " + cnt + unit;
    }

    private static void drawSignatureBlock(
            PdfContentByte cb,
            BaseFont song,
            BaseFont hei,
            ElepPdfInput dto,
            String hospitalSealPath,
            float medBottom,
            boolean herbal) throws DocumentException {
        float lineY = Math.min(medBottom - 18f, 220f);
        if (lineY < 200f) {
            lineY = 200f;
        }
        strokeHLine(cb, MARGIN_X, CONTENT_RIGHT, lineY, 1.0f);

        float y = lineY - 16f;
        drawWrapped(cb, song, 8.5f, DISCLAIMER, MARGIN_X + 2f, y, CONTENT_RIGHT - MARGIN_X - 4f, 11f);
        y -= 28f;

        float left = MARGIN_X + 2f;
        float mid = PAGE_W / 2f + 8f;

        String doctorLine = buildPersonLine(dto.getPrscDrName(), dto.getPrscDrCode());
        String pharLine = buildPersonLine(dto.getPharName(), dto.getPharCode());
        // 左右分栏：签名图与标签同一水平线，且不跨到对侧栏
        drawPersonWithOptionalSign(
            cb, song, hei, "开方医师：", doctorLine, dto.getPrscDrSignImage(), left, y, mid - 12f);
        drawPersonWithOptionalSign(
            cb, song, hei, "审核药师：", pharLine, dto.getPharSignImage(), mid, y, CONTENT_RIGHT);

        y -= 20f;
        drawLabeled(cb, song, hei, 10.5f, "药店药师：", "", left, y);
        drawLabeled(cb, song, hei, 10.5f, "调配：", nullToEmpty(dto.getDisRevPharName()), mid, y);

        y -= 20f;
        drawLabeled(cb, song, hei, 10.5f, "核对/发药：", nullToEmpty(dto.getCheckPharName()), left, y);
        drawLabeled(cb, song, hei, 10.5f, "药品金额：", nullToEmpty(dto.getDrugAmount()), mid, y);

        // 处方章放在「以下空白」右侧空白区（签名分隔线之上），避免压住医师/药师行
        float sealCenterX = CONTENT_RIGHT - 78f;
        float sealCenterY = lineY + 58f;
        float sealTopLimit = medBottom + 86f;
        if (sealCenterY > sealTopLimit) {
            sealCenterY = sealTopLimit;
        }
        if (!addSealImage(cb, hospitalSealPath, sealCenterX, sealCenterY)) {
            drawProgrammaticSeal(
                cb, song, hei, nullToEmpty(dto.getOrgName()), sealCenterX, sealCenterY, herbal);
        }

        y -= 26f;
        drawText(cb, hei, 10f, "注意：", left, y);
        y -= 15f;
        for (String note : NOTE_LINES) {
            drawText(cb, song, 9f, note, left, y);
            y -= 13f;
        }
    }

    private static String[] resolveRxTypeBoxLines(String rxTypeCode) {
        // 样例固定「普通 / 药品处方」；中药类别略作区分
        if (rxTypeCode != null) {
            String t = rxTypeCode.trim();
            if ("2".equals(t) || "4".equals(t) || "6".equals(t) || "9".equals(t)) {
                return new String[]{"普通", "中药处方"};
            }
        }
        return new String[]{"普通", "药品处方"};
    }

    private static String buildPersonLine(String name, String code) {
        String n = nullToEmpty(name).trim();
        String c = nullToEmpty(code).trim();
        if (n.isBlank()) {
            return c;
        }
        if (c.isBlank()) {
            return n;
        }
        return n + "  " + c;
    }

    /**
     * 签名区人员行：标签 + 可选手写签名图 + 姓名/医保码。
     * <p>签名图与标签同一水平中线；宽度限制在本栏 {@code columnRight} 内，避免医师签图像跨到药师栏。</p>
     */
    private static void drawPersonWithOptionalSign(
            PdfContentByte cb,
            BaseFont song,
            BaseFont hei,
            String label,
            String personLine,
            String signImageSource,
            float x,
            float y,
            float columnRight) throws DocumentException {
        final float fontSize = 10.5f;
        drawText(cb, hei, fontSize, label, x, y);
        float cursor = x + stringWidth(hei, fontSize, label) + 3f;
        float remain = columnRight - cursor;
        if (remain < 24f) {
            return;
        }
        float signMaxW = Math.min(70f, remain);
        float signMaxH = 18f;
        boolean drewSign = addHandSignImage(cb, signImageSource, cursor, y, signMaxW, signMaxH, fontSize);
        if (drewSign) {
            cursor += signMaxW + 4f;
        }
        if (!nullToEmpty(personLine).isBlank() && cursor + 8f < columnRight) {
            drawText(cb, song, fontSize, personLine.trim(), cursor, y);
        }
    }

    /** 手写签名：Base64 / data URL / classpath: / 文件路径；失败则静默跳过。 */
    private static boolean addHandSignImage(
            PdfContentByte cb,
            String source,
            float leftX,
            float textBaselineY,
            float maxW,
            float maxH,
            float labelFontSize) {
        if (source == null || source.isBlank()) {
            return false;
        }
        try {
            Image img = loadFlexibleImage(source.trim());
            if (img == null) {
                return false;
            }
            img.scaleToFit(maxW, maxH);
            // 与标签文字同一视觉水平线（以字高中线对齐），避免签名飘在标签上方
            float textCenterY = textBaselineY + labelFontSize * 0.32f;
            float imgY = textCenterY - img.getScaledHeight() / 2f;
            img.setAbsolutePosition(leftX, imgY);
            cb.addImage(img);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String formatDrugSpecQty(ElepPdfInput.MedDetail med) {
        String spec = nullToEmpty(med.getDrugSpec()).trim();
        String cnt = nullToEmpty(med.getDrugCnt()).trim();
        String unit = nullToEmpty(med.getDrugDosunt()).trim();
        if (!spec.isBlank() && !cnt.isBlank()) {
            return spec + " X" + cnt + (unit.isBlank() ? "" : " " + unit);
        }
        if (!spec.isBlank()) {
            return spec;
        }
        if (!cnt.isBlank()) {
            return "X" + cnt + (unit.isBlank() ? "" : " " + unit);
        }
        return "";
    }

    private static String formatDrugUsageLine(ElepPdfInput.MedDetail med) {
        StringBuilder sb = new StringBuilder("用法用量：");
        boolean appended = false;
        String way = nullToEmpty(med.getMedWay()).trim();
        if (!way.isBlank()) {
            sb.append(way);
            appended = true;
        }
        String dose = nullToEmpty(med.getSinDoscnt()).trim() + nullToEmpty(med.getSinDosunt()).trim();
        if (!dose.isBlank()) {
            if (appended) {
                sb.append("，");
            }
            sb.append(dose).append("/次");
            appended = true;
        }
        String freq = firstNonBlank(med.getUsedFrquName(), med.getUsedFrquCodg());
        if (!freq.isBlank()) {
            if (appended) {
                sb.append("，");
            }
            sb.append(freq.trim());
        }
        return sb.toString();
    }

    private static String formatPrscDateTime(ElepPdfInput dto) {
        if (dto.getPrscTime() == null) {
            return "";
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(dto.getPrscTime());
    }

    private static boolean addSealImage(PdfContentByte cb, String hospitalSealPath, float centerX, float centerY) {
        if (hospitalSealPath == null || hospitalSealPath.isBlank()) {
            return false;
        }
        try {
            Image seal = loadFlexibleImage(hospitalSealPath.trim());
            if (seal == null) {
                return false;
            }
            seal.scaleToFit(96f, 96f);
            seal.setAbsolutePosition(centerX - seal.getScaledWidth() / 2f, centerY - seal.getScaledHeight() / 2f);
            cb.addImage(seal);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * 加载图片：支持 {@code data:image/*;base64,}、纯 Base64、{@code classpath:}、本地文件路径。
     */
    private static Image loadFlexibleImage(String source) throws IOException {
        if (source == null || source.isBlank()) {
            return null;
        }
        String trimmed = source.trim();
        if (trimmed.regionMatches(true, 0, "data:image/", 0, "data:image/".length())) {
            int comma = trimmed.indexOf(',');
            if (comma < 0 || comma >= trimmed.length() - 1) {
                return null;
            }
            byte[] bytes = Base64.getDecoder().decode(trimmed.substring(comma + 1).trim());
            return Image.getInstance(bytes);
        }
        if (looksLikeRawBase64(trimmed)) {
            byte[] bytes = Base64.getDecoder().decode(trimmed);
            return Image.getInstance(bytes);
        }
        if (trimmed.startsWith("classpath:")) {
            String resource = trimmed.substring("classpath:".length()).trim();
            if (resource.startsWith("/")) {
                resource = resource.substring(1);
            }
            return readClasspathImage(resource);
        }
        Path path = Paths.get(trimmed);
        if (!Files.isRegularFile(path)) {
            return readClasspathImage(trimmed.replace('\\', '/'));
        }
        return Image.getInstance(path.toAbsolutePath().toString());
    }

    private static boolean looksLikeRawBase64(String s) {
        if (s.length() < 64) {
            return false;
        }
        if (s.contains("/") || s.contains("\\") || s.contains(":")) {
            // 路径或 data URL 已在上游处理；含路径分隔符的不当作 Base64
            if (!(s.startsWith("iVBOR") || s.startsWith("/9j/") || s.startsWith("R0lGOD"))) {
                return false;
            }
        }
        for (int i = 0; i < Math.min(s.length(), 120); i++) {
            char ch = s.charAt(i);
            boolean ok = (ch >= 'A' && ch <= 'Z')
                || (ch >= 'a' && ch <= 'z')
                || (ch >= '0' && ch <= '9')
                || ch == '+'
                || ch == '/'
                || ch == '='
                || ch == '\n'
                || ch == '\r';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static Image readClasspathImage(String resource) throws IOException {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        if (cl == null) {
            cl = ElepPdfDrawService.class.getClassLoader();
        }
        try (var in = cl.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            return Image.getInstance(in.readAllBytes());
        }
    }

    /** 无章图时绘制椭圆章；饮片自费用「处方专用章」，西药医保外配用「医保外配处方专用章」。 */
    private static void drawProgrammaticSeal(
            PdfContentByte cb,
            BaseFont song,
            BaseFont hei,
            String orgName,
            float cx,
            float cy,
            boolean herbal) {
        float rx = 58f;
        float ry = 38f;
        cb.saveState();
        cb.setColorStroke(new Color(200, 16, 16));
        cb.setColorFill(new Color(200, 16, 16));
        cb.setLineWidth(1.6f);
        cb.ellipse(cx - rx, cy - ry, cx + rx, cy + ry);
        cb.stroke();
        cb.setLineWidth(0.8f);
        cb.ellipse(cx - rx + 4f, cy - ry + 3f, cx + rx - 4f, cy + ry - 3f);
        cb.stroke();

        String name = orgName.isBlank() ? "定点医疗机构" : orgName;
        if (name.length() > 12) {
            name = name.substring(0, 12);
        }
        cb.setColorFill(new Color(200, 16, 16));
        drawCentered(cb, hei, 9f, name, cx, cy + 8f);
        drawCentered(cb, song, 9f, herbal ? "处方专用章" : "医保外配处方专用章", cx, cy - 10f);
        cb.restoreState();
    }

    private static Image createQrImage(String content, int size) throws DocumentException {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size);
            BufferedImage buffered = MatrixToImageWriter.toBufferedImage(matrix);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(buffered, "png", baos);
            return Image.getInstance(baos.toByteArray());
        } catch (Exception e) {
            throw new DocumentException("生成追溯码二维码失败: " + e.getMessage());
        }
    }

    private static BaseFont resolveSongFont() throws DocumentException, IOException {
        BaseFont font = cachedSong;
        if (font != null) {
            return font;
        }
        synchronized (ElepPdfDrawService.class) {
            if (cachedSong == null) {
                String[] candidates = {
                        "C:\\Windows\\Fonts\\simsun.ttc,0",
                        "C:\\Windows\\Fonts\\simsun.ttf",
                        "C:\\Windows\\Fonts\\msyh.ttc,0",
                        "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc,0",
                        "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc,0"
                };
                cachedSong = createFirstAvailableFont(candidates);
            }
            return cachedSong;
        }
    }

    private static BaseFont resolveHeiFont(BaseFont fallback) throws DocumentException, IOException {
        BaseFont font = cachedHei;
        if (font != null) {
            return font;
        }
        synchronized (ElepPdfDrawService.class) {
            if (cachedHei == null) {
                String[] candidates = {
                        "C:\\Windows\\Fonts\\simhei.ttf",
                        "C:\\Windows\\Fonts\\msyhbd.ttc,0",
                        "C:\\Windows\\Fonts\\msyh.ttc,0",
                        "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc,0"
                };
                try {
                    cachedHei = createFirstAvailableFont(candidates);
                } catch (BusinessException ignored) {
                    cachedHei = fallback;
                }
            }
            return cachedHei;
        }
    }

    private static BaseFont createFirstAvailableFont(String[] candidates) throws DocumentException, IOException {
        for (String path : candidates) {
            String file = path.contains(",") ? path.substring(0, path.indexOf(',')) : path;
            if (Files.exists(Paths.get(file))) {
                return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            }
        }
        throw new BusinessException("ELEP_PDF_FONT_MISSING", "未找到可用中文字体，无法绘制处方签");
    }

    private static void drawLabeled(
            PdfContentByte cb, BaseFont song, BaseFont hei, float size, String label, String value, float x, float y) {
        drawText(cb, hei, size, label, x, y);
        float labelW = stringWidth(hei, size, label);
        drawText(cb, song, size, nullToEmpty(value), x + labelW, y);
    }

    private static void drawWrapped(
            PdfContentByte cb, BaseFont font, float size, String text, float x, float y, float maxWidth, float leading) {
        String content = nullToEmpty(text);
        if (content.isBlank()) {
            return;
        }
        StringBuilder line = new StringBuilder();
        float cursorY = y;
        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            line.append(ch);
            if (stringWidth(font, size, line.toString()) > maxWidth) {
                line.deleteCharAt(line.length() - 1);
                drawText(cb, font, size, line.toString(), x, cursorY);
                cursorY -= leading;
                line.setLength(0);
                line.append(ch);
            }
        }
        if (!line.isEmpty()) {
            drawText(cb, font, size, line.toString(), x, cursorY);
        }
    }

    private static void drawText(PdfContentByte cb, BaseFont font, float size, String text, float x, float y) {
        cb.beginText();
        cb.setFontAndSize(font, size);
        cb.setColorFill(Color.BLACK);
        cb.setTextMatrix(x, y);
        cb.showText(nullToEmpty(text));
        cb.endText();
    }

    private static void drawCentered(PdfContentByte cb, BaseFont font, float size, String text, float cx, float y) {
        float w = stringWidth(font, size, nullToEmpty(text));
        drawText(cb, font, size, text, cx - w / 2f, y);
    }

    private static float stringWidth(BaseFont font, float size, String text) {
        return font.getWidthPoint(nullToEmpty(text), size);
    }

    private static void strokeHLine(PdfContentByte cb, float x1, float x2, float y, float width) {
        cb.setColorStroke(Color.BLACK);
        cb.setLineWidth(width);
        cb.moveTo(x1, y);
        cb.lineTo(x2, y);
        cb.stroke();
    }

    private static void strokeDashedHLine(PdfContentByte cb, float x1, float x2, float y) {
        cb.saveState();
        cb.setColorStroke(Color.BLACK);
        cb.setLineWidth(0.7f);
        cb.setLineDash(2.5f, 2f, 0f);
        cb.moveTo(x1, y);
        cb.lineTo(x2, y);
        cb.stroke();
        cb.restoreState();
    }

    private static void ensureParentDir(String filePath) throws IOException {
        Path parent = Paths.get(filePath).getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a.trim();
        }
        if (b != null && !b.isBlank()) {
            return b.trim();
        }
        return "";
    }
}
