package com.company.sales.module.channel.agent.tool;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R9-09 / R6-03：{@link RepoReadTool} 行区间读取的成本护栏与越界语义。
 *
 * slice() 是回填进对话历史的唯一入口，智能体每轮都会重发整段历史，
 * 所以「请求越界时退化为整份文件」会近似平方级烧 token，也泄露超出允许范围的内容。
 * 这里用反射直测私有纯函数 slice，锁死以下契约：
 *   - startLine 超过文件总行数 → null（不回退整份文件）；
 *   - startLine &gt; endLine → null（参数矛盾不返回整份文件）；
 *   - 正常区间 → 1 基含两端的切片，并按剩余行数截断。
 */
class RepoReadToolSliceTest {

    private static String slice(String content, Integer startLine, Integer endLine, int remaining)
            throws Exception {
        Method m = RepoReadTool.class.getDeclaredMethod(
                "slice", String.class, Integer.class, Integer.class, int.class);
        m.setAccessible(true);
        return (String) m.invoke(null, content, startLine, endLine, remaining);
    }

    private static String lines(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= n; i++) {
            sb.append("line").append(i);
            if (i < n) sb.append('\n');
        }
        return sb.toString();
    }

    @Test
    void 起始行超过总行数返回null不回退整份文件() throws Exception {
        String content = lines(10);
        assertNull(slice(content, 100, null, 700),
                "startLine 越界必须返回 null，否则整份文件会被回填进历史");
    }

    @Test
    void startLine大于endLine返回null() throws Exception {
        String content = lines(10);
        assertNull(slice(content, 8, 3, 700), "参数矛盾不能退化成整份文件");
    }

    @Test
    void 正常区间带行号且含两端() throws Exception {
        String content = lines(10);
        String out = slice(content, 3, 5, 700);
        assertNotNull(out);
        assertTrue(out.startsWith("3: line3"), out);
        assertTrue(out.contains("4: line4"), out);
        assertTrue(out.contains("5: line5"), out);
        assertFalse(out.contains("6: line6"), "不应包含区间外内容");
    }

    @Test
    void 空文件按单空行处理不返回整份内容() throws Exception {
        // 空内容按 split 得到 1 个空行，切片是「1: 」这一行标记；关键是绝不回退成整份文件之外的内容
        String out = slice("", 1, 1, 700);
        assertNotNull(out);
        assertTrue(out.startsWith("1: "), out);
    }

    @Test
    void 按剩余行数截断并给出上限提示() throws Exception {
        String content = lines(100);
        String out = slice(content, 1, null, 3);
        assertNotNull(out);
        assertTrue(out.contains("1: line1"), out);
        assertTrue(out.contains("2: line2"), out);
        assertTrue(out.contains("3: line3"), out);
        assertTrue(out.contains("已到行数上限"), "被截断时应提示已达上限");
        assertFalse(out.contains("4: line4"), "不得超出 remaining 行数");
    }

    @Test
    void 默认区间读取整份有限文件() throws Exception {
        String content = lines(5);
        String out = slice(content, null, null, 700);
        assertNotNull(out);
        assertTrue(out.contains("1: line1"), out);
        assertTrue(out.contains("5: line5"), out);
    }
}
