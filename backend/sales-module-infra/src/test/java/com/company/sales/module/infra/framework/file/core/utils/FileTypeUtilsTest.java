package com.company.sales.module.infra.framework.file.core.utils;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FileTypeUtils} 的单元测试
 */
public class FileTypeUtilsTest {

    @Test
    public void testWriteAttachment_contentDispositionEncodeFilename() throws Exception {
        // 准备参数
        MockHttpServletResponse response = new MockHttpServletResponse();
        byte[] content = "test".getBytes(StandardCharsets.UTF_8);

        // 调用
        FileTypeUtils.writeAttachment(response, "中文 100%+文件.txt", content);

        // 断言
        assertEquals("attachment;filename=\"__ 100%+__.txt\";"
                + "filename*=UTF-8''%E4%B8%AD%E6%96%87%20100%25+%E6%96%87%E4%BB%B6.txt",
                response.getHeader("Content-Disposition"));
        assertArrayEquals(content, response.getContentAsByteArray());
        // F-08：附件响应必须带 nosniff
        assertEquals("nosniff", response.getHeader("X-Content-Type-Options"));
    }

    @Test
    public void testWriteAttachment_svgForcedAttachment() throws Exception {
        // 构造一个最小 SVG（Tika 会识别为 image/svg+xml）
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>";
        byte[] content = svg.getBytes(StandardCharsets.UTF_8);
        MockHttpServletResponse response = new MockHttpServletResponse();

        FileTypeUtils.writeAttachment(response, "evil.svg", content);

        // SVG 绝不能 inline，必须 attachment，且类型衰减为纯文本 + nosniff
        assertTrue(response.getHeader("Content-Disposition").startsWith("attachment"));
        assertEquals("nosniff", response.getHeader("X-Content-Type-Options"));
        assertTrue(response.getContentType().startsWith("text/plain"));
    }

    @Test
    public void testWriteAttachment_xmlAttachment() throws Exception {
        // 数电发票 XML：不 inline，必须 attachment + nosniff
        byte[] content = "<?xml version=\"1.0\"?><Invoice/>".getBytes(StandardCharsets.UTF_8);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FileTypeUtils.writeAttachment(response, "invoice.xml", content);
        assertTrue(response.getHeader("Content-Disposition").startsWith("attachment"));
        assertEquals("nosniff", response.getHeader("X-Content-Type-Options"));
    }

    @Test
    public void testIsForbiddenUpload() {
        // 扩展名黑名单命中
        assertTrue(FileTypeUtils.isForbiddenUpload("<svg/>".getBytes(StandardCharsets.UTF_8), "a.svg"));
        assertTrue(FileTypeUtils.isForbiddenUpload("<html></html>".getBytes(StandardCharsets.UTF_8), "a.html"));
        assertTrue(FileTypeUtils.isForbiddenUpload("alert(1)".getBytes(StandardCharsets.UTF_8), "a.js"));
        // 大小写不敏感
        assertTrue(FileTypeUtils.isForbiddenUpload("<svg/>".getBytes(StandardCharsets.UTF_8), "A.SVG"));
        // 数电发票 XML：上传不拒收（业务需要）；下载仍强制 attachment（见 testWriteAttachment_xmlAttachment）
        assertFalse(FileTypeUtils.isForbiddenUpload("<Invoice/>".getBytes(StandardCharsets.UTF_8), "invoice.xml"));
        // 正常文件不拦
        assertFalse(FileTypeUtils.isForbiddenUpload("hello".getBytes(StandardCharsets.UTF_8), "a.txt"));
        assertFalse(FileTypeUtils.isForbiddenUpload(new byte[]{(byte) 0xFF, (byte) 0xD8}, "a.jpg"));
    }

    @Test
    public void testIsForbiddenUpload_dangerousXmlLike() {
        // 1) XHTML 命名空间（普通写法）
        assertTrue(FileTypeUtils.isForbiddenUpload(
                "<?xml version=\"1.0\"?><html xmlns=\"http://www.w3.org/1999/xhtml\"><body/></html>".getBytes(StandardCharsets.UTF_8),
                "a.xml"));
        // 2) 字符引用绕过：xmlns:h="http://www.w3.org/1999/&#120;html"（SAX 会还原成 xhtml 命名空间）
        assertTrue(FileTypeUtils.isForbiddenUpload(
                "<?xml version=\"1.0\"?><h:html xmlns:h=\"http://www.w3.org/1999/&#120;html\"><h:body/></h:html>".getBytes(StandardCharsets.UTF_8),
                "ref.xml"));
        // 3) SVG 命名空间
        assertTrue(FileTypeUtils.isForbiddenUpload(
                "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8),
                "a.svg"));
        // 4) MathML 命名空间
        assertTrue(FileTypeUtils.isForbiddenUpload(
                "<math xmlns=\"http://www.w3.org/1998/Math/MathML\"><mi>x</mi></math>".getBytes(StandardCharsets.UTF_8),
                "m.xml"));
        // 5) xml-stylesheet 处理指令（可关联 evil.xsl 生成任意内容）
        assertTrue(FileTypeUtils.isForbiddenUpload(
                "<?xml version=\"1.0\"?><?xml-stylesheet type=\"text/xsl\" href=\"evil.xsl\"?><root/>".getBytes(StandardCharsets.UTF_8),
                "pi.xml"));
        // 6) .xsl 直接拒收（无业务需要）
        assertTrue(FileTypeUtils.isForbiddenUpload(
                "<?xml version=\"1.0\"?><xsl:stylesheet xmlns:xsl=\"http://www.w3.org/1999/XSL/Transform\" version=\"1.0\"><xsl:template match=\"/\"/></xsl:stylesheet>".getBytes(StandardCharsets.UTF_8),
                "evil.xsl"));
        assertTrue(FileTypeUtils.isForbiddenUpload("<x/>".getBytes(StandardCharsets.UTF_8), "a.XSLT"));
        // 7) 解析失败（畸形 XML）拒收
        assertTrue(FileTypeUtils.isForbiddenUpload(
                "<root><unclosed></root>".getBytes(StandardCharsets.UTF_8), "bad.xml"));
        // 8) DOCTYPE（XXE/实体放大）拒收
        assertTrue(FileTypeUtils.isForbiddenUpload(
                "<?xml version=\"1.0\"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><foo>&xxe;</foo>".getBytes(StandardCharsets.UTF_8),
                "xxe.xml"));
    }

    @Test
    public void testIsForbiddenUpload_xmlLargePadding() {
        // >8KB 填充后再放危险命名空间：旧的「只读前 8KB」会漏，SAX 全文解析必须捕获
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\"?><root><pad>");
        for (int i = 0; i < 20000; i++) sb.append('a');
        sb.append("</pad><h:html xmlns:h=\"http://www.w3.org/1999/xhtml\"/></root>");
        assertTrue(FileTypeUtils.isForbiddenUpload(sb.toString().getBytes(StandardCharsets.UTF_8), "big.xml"));
    }

    @Test
    public void testIsForbiddenUpload_xmlUtf16Bom() throws Exception {
        // UTF-16 + BOM 编码的危险 XML：SAX 按 BOM/声明编码解析仍应命中 xhtml 命名空间
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-16\"?><html xmlns=\"http://www.w3.org/1999/xhtml\"><body/></html>";
        byte[] utf16 = xml.getBytes(java.nio.charset.StandardCharsets.UTF_16); // 自带 BOM
        assertTrue(FileTypeUtils.isForbiddenUpload(utf16, "u16.xml"));
    }

    @Test
    public void testIsForbiddenUpload_xmlOnlineFlagPass() {
        // 普通属性 OnlineFlag 不应被误杀（旧 \son\w+\s*= 正则会把 OnlineFlag 当 on* 事件）
        assertFalse(FileTypeUtils.isForbiddenUpload(
                "<?xml version=\"1.0\"?><Item OnlineFlag=\"1\"><Name>阀门</Name></Item>".getBytes(StandardCharsets.UTF_8),
                "item.xml"));
    }

    @Test
    public void testIsForbiddenUpload_realInvoiceXmlPass() {
        // 结构接近国家税务总局数电发票 XML 的正常文件必须放行
        String invoice = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<Fpkjxx><Header><Dh>0000000001</Dh><Kprq>2026-12-11</Kprq></Header>"
                + "<EInvoice><BasicInformation><SellerName>某某科技有限公司</SellerName>"
                + "<BuyerName>某某渠道商</BuyerName><TotalAmount>1000.00</TotalAmount>"
                + "<TaxRate>0.06</TaxRate></BasicInformation>"
                + "<IssuItemInformation><ItemName>技术服务费</ItemName><Quantity>1</Quantity>"
                + "<Amount>1000.00</Amount></IssuItemInformation></EInvoice></Fpkjxx>";
        assertFalse(FileTypeUtils.isForbiddenUpload(invoice.getBytes(StandardCharsets.UTF_8), "dzfp.xml"));
    }

    @Test
    public void testIsInlineSafeImage() {
        assertTrue(FileTypeUtils.isInlineSafeImage("image/png"));
        assertTrue(FileTypeUtils.isInlineSafeImage("image/jpeg"));
        assertFalse(FileTypeUtils.isInlineSafeImage("image/svg+xml"));
        assertFalse(FileTypeUtils.isInlineSafeImage("text/html"));
    }

}
