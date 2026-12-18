package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;



/**
 * {@link ChannelDevRepoAnalysisService} 的纯函数辅助：文件树压缩、关键文件挑选、密钥脱敏、
 * 角色映射、命中判断等无副作用算法。抽出来仅为让主类瘦身，逻辑与行为完全不变。
 */
final class ChannelDevRepoAnalysisSupport {

    private static final int KEY_FILE_LIMIT = 20;

    private ChannelDevRepoAnalysisSupport() {
    }

    /** 依赖与构建产物、二进制不进文件树 */
    static final Pattern SKIP_PATH = Pattern.compile(
            "(^|/)(node_modules|dist|build|target|out|\\.git|\\.idea|vendor|coverage)(/|$)|\\."
                    + "(png|jpe?g|gif|svg|ico|webp|woff2?|ttf|eot|mp4|zip|jar|war|class|so|dll|exe|pdf)$",
            Pattern.CASE_INSENSITIVE);

    /** 按优先级取的关键文件（正则，匹配完整路径） */
    static final List<Pattern> KEY_FILE_PATTERNS = List.of(
            Pattern.compile("(^|/)(README|readme)\\.(md|txt)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)docs?/[^/]+\\.(md|txt)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)(package\\.json|pom\\.xml|build\\.gradle|go\\.mod|requirements\\.txt|composer\\.json)$"),
            Pattern.compile("(^|/)src/(router|routes|menu|menus)[^/]*\\.(js|ts|vue|json)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)(application|bootstrap)[^/]*\\.(yml|yaml|properties)$"),
            Pattern.compile("(^|/)(docker-compose[^/]*\\.(yml|yaml)|\\.env(\\.[a-z]+)?)$"),
            // 后端接口清单（只取类名与映射路径，不取实现）、菜单初始化 SQL、页面标题/多语言
            Pattern.compile("(^|/)src/main/java/.*Controller\\.java$"),
            Pattern.compile("(^|/)[^/]*(menu|init|seed)[^/]*\\.sql$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)(i18n|locales?|lang)/[^/]+\\.(json|ts|js|yml)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)src/(views|pages)/[^/]+/index\\.(vue|tsx|jsx)$", Pattern.CASE_INSENSITIVE),
            // uni-app / 小程序页面（页面路径本身就是功能清单）
            Pattern.compile("(^|/)pages/[^/]+/[^/]+\\.(vue|nvue|json)$", Pattern.CASE_INSENSITIVE),
            // 前端路由 / 菜单配置（路径与标题能直接反映功能）
            Pattern.compile("(^|/)src/router/[^/]+\\.(ts|js)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)src/(api|services)/[^/]+\\.(ts|js)$", Pattern.CASE_INSENSITIVE));

    /** 脱敏：密钥、令牌、密码、AccessKey、私钥块、连接串里的密码 */
    static final Pattern[] SECRETS = {
            // JSON 写法："password": "xxx"
            Pattern.compile("(?i)\"(api[_-]?key|secret|token|password|passwd|pwd|access[_-]?key|private[_-]?key)\"\\s*:\\s*\"([^\"]{4,})\""),
            Pattern.compile("(?i)(api[_-]?key|secret|token|password|passwd|pwd|access[_-]?key|private[_-]?key)\\s*[:=]\\s*[\"']?([A-Za-z0-9_\\-/+.]{6,})"),
            Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z ]*PRIVATE KEY-----"),
            Pattern.compile("(?i)((?:jdbc|mysql|redis|mongodb)[^\\s\"']*://[^\\s\"']*:)([^\\s\"'@]+)(@)")};

    /** 打码了几处：直接数正则命中次数，不用长度差估 */
    static int redactedCount(String text) {
        int count = 0;
        for (Pattern pattern : SECRETS) {
            java.util.regex.Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                count++;
            }
        }
        return count;
    }

    /** 分析报告的项目类型 → 仓库角色 */
    static String mapRole(String projectType) {
        String value = StrUtil.blankToDefault(projectType, "");
        if (value.contains("小程序")) {
            return "小程序";
        }
        if (value.contains("管理后台")) {
            return "管理后台";
        }
        if (value.contains("接口") || value.contains("服务")) {
            return "接口服务";
        }
        if (value.contains("组件")) {
            return "组件库";
        }
        if (value.contains("脚手架") || value.contains("模板")) {
            return "脚手架";
        }
        if (value.contains("后端")) {
            return "后端";
        }
        if (value.contains("H5") || value.contains("h5") || value.contains("移动") || value.contains("前端")
                || value.contains("大屏")) {
            return "前端";
        }
        return null;
    }

    static ChannelDevRepoAnalysisService.TreeText compressTree(List<String> tree, int budget) {
        List<String> paths = new ArrayList<>();
        int filtered = 0;
        for (String path : tree) {
            if (SKIP_PATH.matcher(path).find()) {
                filtered++;
            } else {
                paths.add(path);
            }
        }
        String joined = String.join("\n", paths);
        if (joined.length() <= budget) {
            return new ChannelDevRepoAnalysisService.TreeText(joined, tree.size(), filtered, paths.size(), false);
        }
        Map<String, Integer> dirs = new LinkedHashMap<>();
        for (String path : paths) {
            String[] parts = path.split("/");
            String dir = parts.length == 1 ? "(根目录)"
                    : parts[0] + (parts.length > 2 ? "/" + parts[1] : "") + "/";
            dirs.merge(dir, 1, Integer::sum);
        }
        StringBuilder compressed = new StringBuilder();
        dirs.forEach((dir, count) -> compressed.append(dir).append("  (").append(count).append(" 个文件)\n"));
        return new ChannelDevRepoAnalysisService.TreeText(StrUtil.maxLength(compressed.toString(), budget),
                tree.size(), filtered, paths.size(), true);
    }

    /** Controller 只留类名与映射路径，不把实现送出去 */
    static String condense(String path, String content) {
        if (!path.endsWith("Controller.java")) {
            return content;
        }
        StringBuilder condensed = new StringBuilder();
        for (String line : content.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("@RequestMapping") || trimmed.startsWith("@GetMapping")
                    || trimmed.startsWith("@PostMapping") || trimmed.startsWith("@PutMapping")
                    || trimmed.startsWith("@DeleteMapping") || trimmed.startsWith("public class")
                    || trimmed.startsWith("class ") || trimmed.startsWith("public interface")) {
                condensed.append(trimmed).append("\n");
            }
        }
        return condensed.toString();
    }

    /** 文件模式 → 中文说明（分析过程里要写「为什么读它」） */
    static String reasonOf(String path) {
        String lower = path.toLowerCase();
        if (lower.contains("readme")) return "项目说明";
        if (lower.startsWith("docs/") || lower.contains("/docs/")) return "文档";
        if (lower.endsWith("package.json") || lower.endsWith("pom.xml") || lower.endsWith("build.gradle")) return "依赖与技术栈";
        if (lower.contains("router") || lower.contains("route")) return "路由";
        if (lower.contains("menu")) return "菜单初始化";
        if (lower.contains("application") && lower.endsWith(".yml")) return "配置";
        if (lower.contains("docker") || lower.contains(".env")) return "部署配置";
        if (lower.contains("controller")) return "接口清单";
        if (lower.contains("init") && lower.endsWith(".sql")) return "菜单初始化";
        if (lower.contains("i18n") || lower.contains("locale")) return "页面文字";
        if (lower.contains("pages.json") || lower.contains("pages/")) return "小程序页面";
        if (lower.endsWith("index.vue") || lower.endsWith("index.tsx")) return "页面";
        if (lower.contains("/api/") || lower.endsWith("api.ts")) return "接口清单";
        return "关键文件";
    }

    static List<ChannelDevRepoAnalysisService.KeyFile> pickKeyFiles(List<String> tree) {
        List<ChannelDevRepoAnalysisService.KeyFile> picked = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Pattern pattern : KEY_FILE_PATTERNS) {
            for (String path : tree) {
                if (SKIP_PATH.matcher(path).find()) {
                    continue;
                }
                if (pattern.matcher(path).find() && seen.add(path)) {
                    picked.add(new ChannelDevRepoAnalysisService.KeyFile(path, reasonOf(path)));
                }
                if (picked.size() >= KEY_FILE_LIMIT) {
                    return picked;
                }
            }
        }
        return picked;
    }

    static String sanitize(String text) {
        String result = text;
        for (Pattern pattern : SECRETS) {
            result = pattern.matcher(result).replaceAll(match -> {
                if (match.groupCount() >= 3 && "@".equals(match.group(3))) {
                    return match.group(1) + "***" + match.group(3);
                }
                if (match.groupCount() >= 2) {
                    // JSON 写法保留引号结构，值打码
                    return match.group(0).contains(":\"") || match.group(0).contains(": \"")
                            ? "\"" + match.group(1) + "\": \"***\"" : match.group(1) + "=***";
                }
                return "***";
            });
        }
        return result;
    }

    /** 客户名出现在哪个文件：在输入里往前找最近的「--- 文件 ---」标题 */
    static String findSource(String input, String name) {
        int idx = input.indexOf(name);
        if (idx < 0) {
            return "—";
        }
        String before = input.substring(0, idx);
        int mark = before.lastIndexOf("--- ");
        if (mark < 0) {
            return "文件树";
        }
        int end = before.indexOf(" ---", mark);
        return end > mark ? before.substring(mark + 4, end).trim() : "文件树";
    }

    /** 依据命中文件树：完全相等，或 AI 给的是目录（前缀），或给了文件名（后缀） */
    static boolean hitTree(List<String> tree, String path) {
        if (StrUtil.isBlank(path)) {
            return false;
        }
        String value = path.trim();
        String prefix = value.endsWith("/") ? value : value + "/";
        for (String item : tree) {
            if (item.equals(value) || item.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
