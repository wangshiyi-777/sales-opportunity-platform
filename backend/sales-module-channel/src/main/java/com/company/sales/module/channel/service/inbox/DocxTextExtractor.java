package com.company.sales.module.channel.service.inbox;

import cn.hutool.core.util.StrUtil;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 从附件里抽纯文本，供「随手丢」把拖进来的 Word / Excel 也交给 AI 拆解。
 *
 * <p><b>为什么不用 POI</b>：项目里 Excel 用的是 {@code cn.idev.excel:fastexcel}，
 * 再引 {@code poi-ooxml} 会和它撞类（方案 §3.5 明确禁止）。
 * 这里全部用 JDK 原生实现：
 * <ul>
 *   <li>{@code .docx}：本质是 zip，读 {@code word/document.xml}，用 StAX 取 {@code <w:t>} 文本；</li>
 *   <li>{@code .xlsx}：同样是 zip，读 {@code xl/sharedStrings.xml} 拿到共享字符串表。</li>
 * </ul>
 *
 * <p>安全：禁用外部实体（防 XXE），解压后文本上限 5MB（防 Zip Bomb）。
 */
public final class DocxTextExtractor {

    /** 单个附件抽出的文本上限 */
    private static final int MAX_CHARS = 5 * 1024 * 1024;

    private DocxTextExtractor() {
    }

    /** 通过 infra 文件服务读二进制（infra_file 只存 path/url，内容在存储里） */
    private static byte[] readBytes(JdbcTemplate jdbcTemplate,
                                    com.company.sales.module.infra.service.file.FileService fileService,
                                    Long fileId) {
        try {
            java.util.List<java.util.Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT config_id, path FROM infra_file WHERE id=? AND deleted=0", fileId);
            if (rows.isEmpty()) {
                return null;
            }
            Object configId = rows.get(0).get("config_id");
            String path = String.valueOf(rows.get(0).get("path"));
            return fileService.getFileContent(configId == null ? null : ((Number) configId).longValue(), path);
        } catch (Exception error) {
            // 文件不存在或读取失败：交给上层当成「抽不到文本」处理
            return null;
        }
    }

    /**
     * docx 正文。
     *
     * @param jdbcTemplate 数据源
     * @param fileId       infra_file 文件编号
     * @return 段落文本，抽不到返回空串
     */
    /**
     * 纯文本文件正文（txt / md / csv 等，非 zip 包）。
     *
     * <p>四期新增：会议转写、微信聊天记录导出的 txt 是最常见的投递来源，
     * 原来没有这个分支，附件被静默跳过，AI 收到的是空正文。
     *
     * <p>编码：优先按 UTF-8 严格解码，失败再按 GB18030（Windows 记事本 / Excel 导出常见），
     * 都不行就按 UTF-8 宽松解码（替换非法字节，不抛异常）。
     */
    public static String plainText(JdbcTemplate jdbcTemplate,
                                   com.company.sales.module.infra.service.file.FileService fileService, Long fileId) {
        byte[] bytes = readBytes(jdbcTemplate, fileService, fileId);
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        String text;
        try {
            java.nio.charset.CharsetDecoder strict = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);
            text = strict.decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException first) {
            try {
                text = new String(bytes, java.nio.charset.Charset.forName("GB18030"));
            } catch (RuntimeException unsupported) {
                text = new String(bytes, StandardCharsets.UTF_8);
            }
        }
        // 去掉 UTF-8 BOM，避免 AI 看到开头的 \uFEFF
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }
        return StrUtil.maxLength(text, MAX_CHARS);
    }

    public static String docxText(JdbcTemplate jdbcTemplate,
                                  com.company.sales.module.infra.service.file.FileService fileService, Long fileId) {
        byte[] bytes = readBytes(jdbcTemplate, fileService, fileId);
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if ("word/document.xml".equals(entry.getName())) {
                    return xmlText(zip);
                }
            }
        } catch (Exception error) {
            return "";
        }
        return "";
    }

    /**
     * xlsx 共享字符串表（单元格文本都在这里）。
     */
    public static String spreadsheetText(JdbcTemplate jdbcTemplate,
                                         com.company.sales.module.infra.service.file.FileService fileService,
                                         Long fileId) {
        byte[] bytes = readBytes(jdbcTemplate, fileService, fileId);
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if ("xl/sharedStrings.xml".equals(entry.getName())) {
                    return xmlText(zip);
                }
            }
        } catch (Exception error) {
            return "";
        }
        return "";
    }

    /** StAX 读 XML 里所有元素文本（TX 事件），做成一行一句 */
    private static String xmlText(InputStream input) throws Exception {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        // 防 XXE：关掉 DTD 与外部实体
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        XMLStreamReader reader = factory.createXMLStreamReader(input, StandardCharsets.UTF_8.name());
        StringBuilder text = new StringBuilder();
        try {
            while (reader.hasNext() && text.length() < MAX_CHARS) {
                if (reader.next() == XMLStreamConstants.CHARACTERS) {
                    text.append(reader.getText());
                }
            }
        } finally {
            reader.close();
        }
        // 压掉多余空白：Word 会把每个 run 拆成一个 <w:t>
        return StrUtil.maxLength(text.toString().replaceAll("[ \\t]{2,}", " ").trim(), MAX_CHARS);
    }
}
