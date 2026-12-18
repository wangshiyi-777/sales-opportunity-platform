package com.company.sales.module.infra.framework.file.core.utils;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.http.HttpUtils;
import jakarta.servlet.http.HttpServletResponse;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeTypeException;
import org.apache.tika.mime.MimeTypes;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * 文件类型 Utils
 *
 * @author 渠道商机管理平台
 */
@Slf4j
public class FileTypeUtils {

    private static final Tika TIKA = new Tika();

    /**
     * 允许以 inline 方式在浏览器里直接内联渲染的「安全栅格图片」MIME。
     *
     * <p>刻意排除 {@code image/svg+xml}：SVG 本质是可执行 XML，可在同源上下文中注入脚本（存储型 XSS）。
     * 也排除 {@code text/html}、{@code application/xhtml+xml}、{@code application/xml} 等一切可执行/可解析标记。
     */
    private static final Set<String> INLINE_SAFE_IMAGE_TYPES = Set.of(
            "image/png", "image/jpeg", "image/gif", "image/webp", "image/bmp");

    /**
     * 上传黑名单后缀（小写）：可执行脚本 / 可执行标记类，一律拒绝。
     *
     * <p>双保险：既拦扩展名，也拦 Tika 识别出的 MIME（见 {@link #isForbiddenUpload(byte[], String)}）。
     */
    private static final Set<String> FORBIDDEN_UPLOAD_EXTENSIONS = Set.of(
            "html", "htm", "xhtml", "xht", "shtml", "svg", "svgz",
            "js", "mjs", "cjs", "jsx", "ts", "tsx",
            // 注意：xml / xsl / xslt / xsd / dtd / rss / atom 不进上传黑名单
            // （数电发票等业务确有上传 XML 的需要）；它们的下载仍强制 attachment（非安全栅格图片一律不 inline）。
            "php", "php3", "php4", "php5", "phtml", "jsp", "jspx", "asp", "aspx", "asa", "cer", "cdx",
            "cgi", "pl", "py", "rb", "sh", "bash", "zsh", "bat", "cmd", "ps1", "vbs", "wsf", "wsh",
            "htm5", "mht", "mhtml", "hta", "xhtml5");

    /**
     * 上传黑名单 MIME（精确匹配或前缀匹配）：可执行脚本 / 可执行标记类。
     */
    private static final Set<String> FORBIDDEN_UPLOAD_MIME = Set.of(
            "text/html", "application/xhtml+xml", "image/svg+xml",
            "application/javascript", "text/javascript", "application/x-javascript", "text/ecmascript",
            "application/ecmascript", "application/x-sh",
            // 说明：application/xml / text/xml / rss / atom / xsl / xslt 不在上传黑名单（数电发票 XML 等业务需要），
            // 但它们不是安全栅格图片，下载时一律 attachment + nosniff，不会 inline 执行。
            "application/x-httpd-php", "application/x-msdownload", "text/x-python",
            "application/x-perl", "application/x-ruby", "application/x-csh", "application/x-bash",
            "application/x-shockwave-flash", "application/x-java-applet");

    /**
     * 判断给定 MIME 是否允许以 inline 方式返回（仅安全栅格图片）。
     *
     * @param mineType MIME 类型
     * @return true 表示可以内联渲染
     */
    public static boolean isInlineSafeImage(String mineType) {
        if (mineType == null) {
            return false;
        }
        return INLINE_SAFE_IMAGE_TYPES.contains(mineType.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * 判断上传文件是否命中危险类型黑名单。
     *
     * <p>双重判断：
     * <ol>
     *   <li>扩展名在黑名单（不区分大小写）；</li>
     *   <li>或 Tika 基于内容 + 文件名识别出的 MIME 落在可执行/可执行标记类型。</li>
     * </ol>
     * 任一命中即视为危险，调用方应拒绝上传。
     *
     * @param content 文件内容（可为 null，则仅按文件名判定）
     * @param name    原始文件名
     * @return true 表示危险，应拒绝
     */
    public static boolean isForbiddenUpload(byte[] content, String name) {
        // 1. 扩展名判定
        String extension = StrUtil.isBlank(name) ? null : StrUtil.subAfter(name, ".", true);
        if (StrUtil.isNotBlank(extension)) {
            if (FORBIDDEN_UPLOAD_EXTENSIONS.contains(extension.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        // 2. Tika 内容 + 文件名识别判定
        String mineType;
        try {
            mineType = content != null ? getMineType(content, name) : getMineType(name);
        } catch (Exception e) {
            log.warn("[isForbiddenUpload][文件({}) 类型识别失败，按危险处理]", name, e);
            return true;
        }
        if (StrUtil.isBlank(mineType)) {
            return false;
        }
        String normalized = mineType.trim().toLowerCase(Locale.ROOT);
        if (FORBIDDEN_UPLOAD_MIME.contains(normalized)) {
            return true;
        }
        // 3. XML 类文件用命名空间感知 SAX 全文解析做深度检查（见 isDangerousXmlLike）。
        return isDangerousXmlLike(content, name, normalized);
    }

    /** 允许解析的 XML 类文件大小上限（防御解析放大 / 内存耗尽）。10MB 足以覆盖数电发票等业务 XML。 */
    private static final int MAX_XML_PARSE_BYTES = 10 * 1024 * 1024;

    /** 会触发同源脚本执行的命名空间：XHTML / SVG / MathML。 */
    private static final Set<String> DANGEROUS_NS = Set.of(
            "http://www.w3.org/1999/xhtml",
            "http://www.w3.org/2000/svg",
            "http://www.w3.org/1998/math/mathml");

    /** 明确无业务需要、直接拒收的可执行样式表扩展名。 */
    private static final Set<String> REJECT_XSL_EXTENSIONS = Set.of("xsl", "xslt");

    /**
     * 疑似 XML 类的深度检查（命名空间感知 SAX 全文解析）。
     *
     * <p>为什么不用子串嗅探：字符引用（{@code &#120;html}）、超长填充、UTF-16 BOM、xsl:element 生成脚本等
     * 都能绕过纯文本匹配。这里改用标准 SAX 解析：
     * <ul>
     *   <li>开启 {@code disallow-doctype-decl=true}、关闭外部实体（XXE / 实体放大）；</li>
     *   <li>按 BOM / XML 声明编码解析（交给 SAX 处理 BOM）；</li>
     *   <li>解析失败一律拒收（畸形 XML 不留后门）；</li>
     *   <li>出现 XHTML / SVG / MathML 命名空间元素、或 {@code xml-stylesheet} 处理指令 → 拒收；</li>
     *   <li>{@code .xsl/.xslt} 直接拒收（无业务需要）；</li>
     *   <li>{@code on*} 事件属性只在危险命名空间元素上判定；</li>
     *   <li>文件大小超上限直接拒收（防解析放大）。</li>
     * </ul>
     */
    private static boolean isDangerousXmlLike(byte[] content, String name, String mineType) {
        if (content == null || content.length == 0) {
            return false;
        }
        String ext = name == null ? "" : StrUtil.subAfter(name, ".", true).toLowerCase(Locale.ROOT);
        // .xsl/.xslt 无业务需要，直接拒收
        if (REJECT_XSL_EXTENSIONS.contains(ext)) {
            return true;
        }
        boolean xmlLike = "application/xml".equals(mineType) || "text/xml".equals(mineType)
                || mineType.endsWith("+xml")
                || StrUtil.equalsAny(ext, "xml", "xsl", "xslt", "xsd", "dtd", "rss", "atom", "svg");
        if (!xmlLike) {
            return false;
        }
        // 体积上限：超限拒收（防 SAX 解析放大 / 内存耗尽）
        if (content.length > MAX_XML_PARSE_BYTES) {
            log.warn("[isDangerousXmlLike][文件({}) 超过 XML 解析上限 {} 字节，拒收]", name, MAX_XML_PARSE_BYTES);
            return true;
        }
        try {
            return parseXmlDangerous(content);
        } catch (Throwable e) {
            // 解析失败（畸形 / 受抑制的 DOCTYPE / 外部实体等）：一律拒收
            log.warn("[isDangerousXmlLike][文件({}) XML 解析失败，按危险拒收：{}]", name, e.getMessage());
            return true;
        }
    }

    /** 用命名空间感知 SAX 解析，命中危险命名空间元素 / xml-stylesheet PI / 危险命名空间上的 on* 属性即返回 true。 */
    private static boolean parseXmlDangerous(byte[] content) throws Exception {
        javax.xml.parsers.SAXParserFactory factory = javax.xml.parsers.SAXParserFactory.newInstance();
        // 安全：禁止 DOCTYPE（阻断 XXE / 实体放大）、关闭外部实体、禁止外部 DTD/Schema
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setXIncludeAware(false);
        try { factory.setFeature("http://javax.xml.XMLConstants/feature/secure-processing", true); } catch (Exception ignore) { }

        final boolean[] dangerous = {false};
        org.xml.sax.helpers.DefaultHandler handler = new org.xml.sax.helpers.DefaultHandler() {
            @Override
            public void startElement(String uri, String localName, String qName, org.xml.sax.Attributes attrs) {
                // 出现 XHTML / SVG / MathML 命名空间元素即危险（on* 事件属性只在这些命名空间元素上有意义，
                // 因此普通命名空间下的 <Item OnlineFlag="1"> 不会被误杀）
                if (isDangerousNamespace(uri)) {
                    dangerous[0] = true;
                }
            }

            @Override
            public void processingInstruction(String target, String data) {
                // xml-stylesheet 处理指令可关联外部 XSLT 生成任意内容 → 拒收
                if (target != null && "xml-stylesheet".equalsIgnoreCase(target.trim())) {
                    dangerous[0] = true;
                }
            }
        };
        javax.xml.parsers.SAXParser parser = factory.newSAXParser();
        // 交给 SAX 按 BOM / 声明编码解析输入流（默认即支持 BOM 探测）
        parser.parse(new java.io.ByteArrayInputStream(content), handler);
        return dangerous[0];
    }

    private static boolean isDangerousNamespace(String uri) {
        if (uri == null) {
            return false;
        }
        String u = uri.trim().toLowerCase(Locale.ROOT);
        if (DANGEROUS_NS.contains(u)) {
            return true;
        }
        // 容忍结尾斜杠差异
        String noSlash = u.endsWith("/") ? u.substring(0, u.length() - 1) : u;
        return DANGEROUS_NS.contains(noSlash);
    }

    /**
     * 获得文件的 mineType，对于 doc，jar 等文件会有误差
     *
     * @param data 文件内容
     * @return mineType 无法识别时会返回“application/octet-stream”
     */
    @SneakyThrows
    public static String getMineType(byte[] data) {
        return TIKA.detect(data);
    }

    /**
     * 已知文件名，获取文件类型，在某些情况下比通过字节数组准确，例如使用 jar 文件时，通过名字更为准确
     *
     * @param name 文件名
     * @return mineType 无法识别时会返回“application/octet-stream”
     */
    public static String getMineType(String name) {
        return TIKA.detect(name);
    }

    /**
     * 在拥有文件和数据的情况下，最好使用此方法，最为准确
     *
     * @param data 文件内容
     * @param name 文件名
     * @return mineType 无法识别时会返回“application/octet-stream”
     */
    public static String getMineType(byte[] data, String name) {
        return TIKA.detect(data, name);
    }

    /**
     * 根据 mineType 获得文件后缀
     *
     * 注意：如果获取不到，或者发生异常，都返回 null
     *
     * @param mineType 类型
     * @return 后缀，例如说 .pdf
     */
    public static String getExtension(String mineType) {
        try {
            return MimeTypes.getDefaultMimeTypes().forName(mineType).getExtension();
        } catch (MimeTypeException e) {
            log.warn("[getExtension][获取文件后缀({}) 失败]", mineType, e);
            return null;
        }
    }

    /**
     * 返回附件
     *
     * @param response 响应
     * @param filename 文件名
     * @param content  附件内容
     */
    public static void writeAttachment(HttpServletResponse response, String filename, byte[] content) throws IOException {
        // 设置 header 和 contentType
        String mineType = getMineType(content, filename);
        response.setContentType(mineType);
        // 防御：历史上传的 HTML / SVG / XML / JS 等可执行/可执行标记文件，一律强制按附件下载，禁止浏览器解析执行
        boolean forbidden = isForbiddenUpload(content, filename);
        // 设置内容显示、下载文件名：https://www.cnblogs.com/wq-9/articles/12165056.html
        // 只有「安全栅格图片」才允许 inline；其余（含 SVG / HTML / XML / 一切非图片）强制 attachment
        if (!forbidden && isInlineSafeImage(mineType)) {
            // 参见 https://github.com/YunaiV/channel-sales/issues/692 讨论
            response.setHeader("Content-Disposition", buildContentDisposition("inline", filename));
        } else {
            if (forbidden) {
                // 攻击者可伪造任意后缀/类型；这里按纯文本落地，
                // 不加 nosniff 时浏览器可能仍按声明类型解析，所以下面同时加 nosniff 兜底
                response.setContentType("text/plain; charset=utf-8");
            }
            response.setHeader("Content-Disposition", buildContentDisposition("attachment", filename));
        }
        // 防 MIME 嗅探：禁止浏览器把 text/plain 等猜成可执行类型
        response.setHeader("X-Content-Type-Options", "nosniff");
        // 针对 video 的特殊处理，解决视频地址在移动端播放的兼容性问题
        if (StrUtil.containsIgnoreCase(mineType, "video")) {
            response.setHeader("Accept-Ranges", "bytes");
            response.setHeader("Content-Length", String.valueOf(content.length));
        }
        // 输出附件
        IoUtil.write(response.getOutputStream(), false, content);
    }

    private static String buildContentDisposition(String dispositionType, String filename) {
        return StrUtil.format("{};filename=\"{}\";filename*=UTF-8''{}",
                dispositionType, buildFallbackFilename(filename), HttpUtils.encodeUrlPathSegment(filename));
    }

    private static String buildFallbackFilename(String filename) {
        if (StrUtil.isEmpty(filename)) {
            return "download";
        }
        StringBuilder result = new StringBuilder(filename.length());
        for (int i = 0; i < filename.length(); i++) {
            char ch = filename.charAt(i);
            if (ch == '"' || ch == '\\') {
                result.append('\\').append(ch);
            } else if (ch >= 0x20 && ch <= 0x7E) {
                result.append(ch);
            } else {
                result.append('_');
            }
        }
        return result.toString();
    }

    /**
     * 判断是否是图片
     *
     * @param mineType 类型
     * @return 是否是图片
     */
    public static boolean isImage(String mineType) {
        return StrUtil.startWith(mineType, "image/");
    }

}
