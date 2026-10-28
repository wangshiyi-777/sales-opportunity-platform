package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 仓库深度分析·第一步：侦察（纯程序，不调模型）。
 * 在本地副本上扫出硬事实，产出 scan.json，结果直接放进报告。
 *
 * <p>代码只从本地副本读，没有副本时返回空（调用方退回接口或提示先克隆）。
 */
@Slf4j
@Service
public class ChannelDevScanService {

    /** 单次最多扫多少个文件（防止超大仓库卡住） */
    private static final int MAX_FILES = 4000;
    private static final int MAX_FILE_CHARS = 40000;

    private static final Pattern BACKEND_MAPPING = Pattern.compile(
            "@(Get|Post|Put|Delete|Patch|Request)Mapping\\s*\\(\\s*(?:value\\s*=\\s*)?\\{?\\s*\"([^\"]*)\"");
    private static final Pattern BACKEND_CLASS_MAPPING = Pattern.compile(
            "@RequestMapping\\s*\\(\\s*(?:value\\s*=\\s*)?\\{?\\s*\"([^\"]*)\"");
    private static final Pattern PRE_AUTHORIZE = Pattern.compile("@PreAuthorize\\s*\\(\\s*\"([^\"]*)\"");
    private static final Pattern METHOD_SIG = Pattern.compile(
            "public\\s+[\\w<>,.\\[\\]\\s]+\\s+(\\w+)\\s*\\(([^)]*)\\)");
    private static final Pattern DO_FIELD = Pattern.compile(
            "private\\s+[\\w<>,.\\[\\]]+\\s+(\\w+)\\s*;\\s*(?://\\s*(.*))?");
    private static final Pattern FE_API = Pattern.compile(
            "(?:url|request)\\s*:\\s*[\"'`](/[^\"'`]+)[\"'`]");
    private static final Pattern FE_ROUTE = Pattern.compile(
            "path\\s*:\\s*[\"'`]([^\"'`]+)[\"'`]\\s*,\\s*component");
    private static final Pattern EXTERNAL = Pattern.compile("https?://([a-z0-9.\\-]+\\.[a-z]{2,})", Pattern.CASE_INSENSITIVE);
    private static final Pattern TODO = Pattern.compile("(?i)//\\s*(TODO|FIXME|XXX)");
    /** 被注释掉的 Java 路由注解 */
    private static final Pattern COMMENTED_MAPPING = Pattern.compile("//\\s*@(?:Get|Post|Request)Mapping");
    /** 被注释掉的前端路由：// path: 或块注释里的 path: */
    private static final Pattern COMMENTED_ROUTE = Pattern.compile("(?://|/\\*)\\s*path\\s*:");
    /** 空方法体：签名后紧跟 { 可选 return null;/return; } */
    private static final Pattern EMPTY_METHOD = Pattern.compile(
            "public\\s+[\\w<>,.\\[\\]\\s]+\\s+(\\w+)\\s*\\([^)]*\\)\\s*(?:throws\\s+[\\w,.\\s]+)?\\{\\s*(?:return\\s+null\\s*;|return\\s*;)?\\s*\\}");
    /** 枚举声明 */
    private static final Pattern ENUM_DECL = Pattern.compile("enum\\s+(\\w+)\\s*\\{([^}]*)\\}");
    /** 静态常量 */
    private static final Pattern STATIC_FINAL = Pattern.compile("static\\s+final\\s+[\\w<>\\[\\]]+\\s+(\\w+)\\s*=");
    /** 建表语句 */
    private static final Pattern CREATE_TABLE = Pattern.compile(
            "CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?[`\"']?([\\w.]+)", Pattern.CASE_INSENSITIVE);
    /** 消息队列 / 定时任务 / 第三方 SDK 线索关键词 */
    private static final Map<String, Pattern> MESSAGING_KEYWORDS = new LinkedHashMap<>();
    static {
        for (String keyword : new String[]{"@RabbitListener", "@KafkaListener", "@RocketMQMessageListener",
                "@Scheduled", "@XxlJob", "com.aliyun.", "com.tencentcloudapi.", "com.alipay", "weixin",
                "wx.", "aliyun-", "amqp", "rocketmq", "kafka"}) {
            MESSAGING_KEYWORDS.put(keyword, Pattern.compile(Pattern.quote(keyword)));
        }
    }

    @Resource
    private ChannelDevMirrorService mirrorService;
    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;


    /** 侦察：读本地副本，扫出硬事实 */
    public Map<String, Object> scan(DevRepositoryDO repository) {
        if (!mirrorService.hasMirror(repository)) {
            return null;
        }
        String ref = StrUtil.blankToDefault(repository.getDefaultBranch(), "master");
        List<String> tree = mirrorService.listTree(repository, ref);
        if (tree.isEmpty()) {
            return null;
        }
        Map<String, Object> scan = new LinkedHashMap<>();
        scan.put("fileCount", tree.size());

        // 1) 模块划分：一级目录 + 文件数
        Map<String, Integer> modules = new LinkedHashMap<>();
        for (String path : tree) {
            int slash = path.indexOf('/');
            String module = slash < 0 ? "(根目录)" : path.substring(0, slash);
            modules.merge(module, 1, Integer::sum);
        }
        List<Map<String, Object>> moduleList = new ArrayList<>();
        modules.forEach((name, count) -> moduleList.add(Map.of("name", name, "files", count)));
        moduleList.sort((a, b) -> Integer.compare((int) b.get("files"), (int) a.get("files")));
        scan.put("modules", moduleList.stream().limit(20).toList());

        // 2) 后端接口、实体、权限
        List<Map<String, Object>> apis = new ArrayList<>();
        List<Map<String, Object>> entities = new ArrayList<>();
        List<String> permissions = new ArrayList<>();
        Set<String> apiPaths = new LinkedHashSet<>();
        int todo = 0;
        int testFiles = 0;
        Set<String> domains = new LinkedHashSet<>();
        List<String> commentedRoutes = new ArrayList<>();
        List<String> emptyMethods = new ArrayList<>();
        Set<String> messaging = new LinkedHashSet<>();
        List<Map<String, Object>> enums = new ArrayList<>();
        int scanned = 0;
        for (String path : tree) {
            if (scanned >= MAX_FILES) {
                break;
            }
            String lower = path.toLowerCase();
            if (lower.contains("/test/") || lower.contains("test.") || lower.endsWith("test.java")) {
                testFiles++;
            }
            boolean interesting = lower.endsWith(".java") || lower.endsWith(".ts") || lower.endsWith(".js")
                    || lower.endsWith(".vue") || lower.endsWith(".kt");
            if (!interesting) {
                continue;
            }
            String content = mirrorService.fileContent(repository, ref, path);
            if (content == null || content.length() > MAX_FILE_CHARS) {
                continue;
            }
            scanned++;
            todo += countMatches(TODO, content);
            Matcher ext = EXTERNAL.matcher(content);
            while (ext.find()) {
                String host = ext.group(1).toLowerCase();
                if (!host.contains("w3.org") && !host.contains("localhost") && !host.contains("example.com")
                        && !host.contains("schema")) {
                    domains.add(host);
                }
            }
            if (path.endsWith("Controller.java")) {
                collectApis(path, content, apis, apiPaths, permissions);
            }
            if (path.endsWith("DO.java") || path.endsWith("Entity.java")) {
                collectEntity(path, content, entities);
            }
            collectCommented(path, content, commentedRoutes);
            collectMessaging(path, content, messaging);
            if (path.endsWith(".java")) {
                collectEmptyMethods(path, content, emptyMethods);
                if (path.endsWith("Enum.java") || path.endsWith("Status.java") || path.endsWith("Constant.java")) {
                    collectEnum(path, content, enums);
                }
            }
        }
        scan.put("apis", apis);
        scan.put("apiCount", apis.size());
        scan.put("entities", entities);
        scan.put("permissions", permissions.stream().distinct().limit(200).toList());
        scan.put("permissionCount", permissions.stream().distinct().count());
        scan.put("testFiles", testFiles);
        scan.put("todoCount", todo);
        scan.put("externalDomains", new ArrayList<>(domains));
        scan.put("commentedRoutes", commentedRoutes.stream().limit(100).toList());
        scan.put("emptyMethods", emptyMethods.stream().limit(100).toList());
        scan.put("messaging", new ArrayList<>(messaging));
        scan.put("enums", enums.stream().limit(50).toList());

        // 3) 前端路由与接口调用，以及与后端的对应关系
        List<Map<String, Object>> frontendApis = new ArrayList<>();
        List<String> frontendRoutes = new ArrayList<>();
        for (String path : tree) {
            String lower = path.toLowerCase();
            if (!(lower.endsWith(".ts") || lower.endsWith(".js") || lower.endsWith(".vue"))) {
                continue;
            }
            if (!(lower.contains("/api/") || lower.contains("/router/") || lower.contains("/views/"))) {
                continue;
            }
            String content = mirrorService.fileContent(repository, ref, path);
            if (content == null || content.length() > MAX_FILE_CHARS) {
                continue;
            }
            Matcher api = FE_API.matcher(content);
            while (api.find()) {
                frontendApis.add(Map.of("path", api.group(1), "file", path));
            }
            Matcher route = FE_ROUTE.matcher(content);
            while (route.find()) {
                frontendRoutes.add(route.group(1));
            }
        }
        scan.put("frontendApis", frontendApis.stream().limit(300).toList());
        scan.put("frontendRoutes", frontendRoutes.stream().limit(200).toList());
        // 前端调了、后端没有的接口（粗略按路径段比对，只作线索）
        List<String> unmatched = new ArrayList<>();
        for (Map<String, Object> item : frontendApis) {
            String fePath = String.valueOf(item.get("path"));
            boolean hit = apiPaths.stream().anyMatch(bePath -> similar(fePath, bePath));
            if (!hit) {
                unmatched.add(fePath);
            }
        }
        scan.put("frontendOnlyApis", unmatched.stream().distinct().limit(100).toList());
        // 后端有、前端没调的接口（复用 similar 反向比对）
        List<String> backendUnmatched = new ArrayList<>();
        for (String bePath : apiPaths) {
            boolean hit = frontendApis.stream().anyMatch(item -> similar(String.valueOf(item.get("path")), bePath));
            if (!hit) {
                backendUnmatched.add(bePath);
            }
        }
        scan.put("backendOnlyApis", backendUnmatched.stream().distinct().limit(100).toList());

        // 4) 建表语句：扫 .sql 文件里的 CREATE TABLE
        Set<String> tables = new LinkedHashSet<>();
        int sqlScanned = 0;
        for (String path : tree) {
            if (sqlScanned >= MAX_FILES || tables.size() >= 100) {
                break;
            }
            if (!path.toLowerCase().endsWith(".sql")) {
                continue;
            }
            String content = mirrorService.fileContent(repository, ref, path);
            if (content == null || content.length() > MAX_FILE_CHARS) {
                continue;
            }
            sqlScanned++;
            collectDdl(content, tables);
        }
        scan.put("tableDdl", new ArrayList<>(tables));
        return scan;
    }

    private void collectApis(String path, String content, List<Map<String, Object>> apis,
                             Set<String> apiPaths, List<String> permissions) {
        String base = "";
        Matcher classMapping = BACKEND_CLASS_MAPPING.matcher(content);
        if (classMapping.find()) {
            base = classMapping.group(1);
        }
        String[] lines = content.split("\n");
        for (int index = 0; index < lines.length; index++) {
            Matcher mapping = BACKEND_MAPPING.matcher(lines[index]);
            if (!mapping.find()) {
                continue;
            }
            String method = switch (mapping.group(1)) {
                case "Get" -> "GET";
                case "Post" -> "POST";
                case "Put" -> "PUT";
                case "Delete" -> "DELETE";
                default -> "PATCH";
            };
            String full = (base + "/" + mapping.group(2)).replaceAll("/+", "/");
            // 找同一段里的权限注解和方法名
            String permission = null;
            String name = null;
            for (int look = index; look < Math.min(index + 8, lines.length); look++) {
                Matcher auth = PRE_AUTHORIZE.matcher(lines[look]);
                if (auth.find() && permission == null) {
                    permission = auth.group(1);
                }
                Matcher sig = METHOD_SIG.matcher(lines[look]);
                if (sig.find() && name == null) {
                    name = sig.group(1);
                }
                if (lines[look].contains("{")) {
                    break;
                }
            }
            if (permission != null) {
                permissions.add(permission);
            }
            apiPaths.add(full);
            apis.add(Map.of("method", method, "path", full, "name", StrUtil.blankToDefault(name, ""),
                    "permission", StrUtil.blankToDefault(permission, ""),
                    "evidence", path + ":" + (index + 1)));
        }
    }

    private void collectEntity(String path, String content, List<Map<String, Object>> entities) {
        List<String> fields = new ArrayList<>();
        for (String line : content.split("\n")) {
            Matcher field = DO_FIELD.matcher(line.trim());
            if (field.find()) {
                fields.add(field.group(1) + (StrUtil.isBlank(field.group(2)) ? "" : "（" + field.group(2).trim() + "）"));
            }
        }
        if (!fields.isEmpty()) {
            entities.add(Map.of("file", path, "fields", fields.stream().limit(60).toList()));
        }
    }

    /** 被注释掉的路由 / 接口：Java 的 @XxxMapping 与前端 path:，格式 文件:行号 内容前80字 */
    private void collectCommented(String path, String content, List<String> out) {
        if (out.size() >= 100) {
            return;
        }
        String[] lines = content.split("\n");
        for (int index = 0; index < lines.length && out.size() < 100; index++) {
            String line = lines[index];
            if (COMMENTED_MAPPING.matcher(line).find() || COMMENTED_ROUTE.matcher(line).find()) {
                String text = line.trim();
                if (text.length() > 80) {
                    text = text.substring(0, 80);
                }
                out.add(path + ":" + (index + 1) + " " + text);
            }
        }
    }

    /** 空方法体：格式 文件:方法名 */
    private void collectEmptyMethods(String path, String content, List<String> out) {
        if (out.size() >= 100) {
            return;
        }
        Matcher matcher = EMPTY_METHOD.matcher(content);
        while (matcher.find() && out.size() < 100) {
            out.add(path + ":" + matcher.group(1));
        }
    }

    /** 消息队列 / 定时任务 / 第三方 SDK 线索：格式 文件:命中关键词 */
    private void collectMessaging(String path, String content, Set<String> out) {
        if (out.size() >= 100) {
            return;
        }
        for (Map.Entry<String, Pattern> entry : MESSAGING_KEYWORDS.entrySet()) {
            if (out.size() >= 100) {
                return;
            }
            if (entry.getValue().matcher(content).find()) {
                out.add(path + ":" + entry.getKey());
            }
        }
    }

    /** 枚举与状态常量 */
    private void collectEnum(String path, String content, List<Map<String, Object>> out) {
        if (out.size() >= 50) {
            return;
        }
        List<String> values = new ArrayList<>();
        String name = null;
        Matcher decl = ENUM_DECL.matcher(content);
        if (decl.find()) {
            name = decl.group(1);
            String body = decl.group(2);
            int semi = body.indexOf(';');
            if (semi >= 0) {
                body = body.substring(0, semi);
            }
            for (String part : body.split(",")) {
                String value = part.trim();
                int paren = value.indexOf('(');
                if (paren >= 0) {
                    value = value.substring(0, paren).trim();
                }
                if (value.matches("\\w+")) {
                    values.add(value);
                }
            }
        }
        Matcher constant = STATIC_FINAL.matcher(content);
        while (constant.find()) {
            values.add(constant.group(1));
        }
        if (values.isEmpty()) {
            return;
        }
        List<String> distinct = values.stream().distinct().limit(40).toList();
        String entryName = name != null ? name
                : StrUtil.subBefore(StrUtil.subAfter(path, "/", true), ".", false);
        out.add(Map.of("file", path, "name", entryName, "values", distinct));
    }

    /** 建表语句：收集表名 */
    private void collectDdl(String content, Set<String> tables) {
        Matcher matcher = CREATE_TABLE.matcher(content);
        while (matcher.find() && tables.size() < 100) {
            tables.add(matcher.group(1));
        }
    }

    private static boolean similar(String frontend, String backend) {
        String a = frontend.replaceAll("/\\$\\{[^}]*\\}", "/").replaceAll("/+", "/");
        String b = backend.replaceAll("\\{[^}]*\\}", "").replaceAll("/+", "/");
        String[] aParts = a.split("/");
        String[] bParts = b.split("/");
        int hit = 0;
        for (String part : aParts) {
            if (part.length() < 3) {
                continue;
            }
            for (String other : bParts) {
                if (other.contains(part) || part.contains(other)) {
                    hit++;
                    break;
                }
            }
        }
        return hit >= Math.max(2, aParts.length - 2);
    }

    private static int countMatches(Pattern pattern, String text) {
        int count = 0;
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    /** 跑一次侦察并落库（写进最近一条分析的 scan_json；没有分析记录就补一条） */
    public Map<String, Object> runScan(DevRepositoryDO repository) {
        Map<String, Object> scan = scan(repository);
        if (scan == null) {
            return null;
        }
        String json = JsonUtils.toJsonString(scan);
        int updated = jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET scan_json=? WHERE tenant_id=? AND id=?"
                        + " AND id = (SELECT id FROM (SELECT id FROM channel_dev_repo_analysis WHERE tenant_id=?"
                        + " AND repository_id=? AND deleted=0 ORDER BY id DESC LIMIT 1) t)",
                json, ChannelTenantContext.tenantId(), latestId(repository.getId()),
                ChannelTenantContext.tenantId(), repository.getId());
        if (updated == 0) {
            jdbcTemplate.update("INSERT INTO channel_dev_repo_analysis(repository_id, head_sha, status, level,"
                            + " scan_json, model_id, prompt_version, input_tokens, output_tokens, duration_ms,"
                            + " finished_time, tenant_id)"
                            + " VALUES(?, '', 'completed', 'quick', ?, 0, 'scan-v1', 0, 0, 0, NOW(), ?)",
                    repository.getId(), json, ChannelTenantContext.tenantId());
        }
        return scan;
    }

    private Long latestId(Long repositoryId) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM channel_dev_repo_analysis WHERE tenant_id=?"
                + " AND repository_id=? AND deleted=0 ORDER BY id DESC LIMIT 1", Long.class,
                ChannelTenantContext.tenantId(), repositoryId);
        return ids.isEmpty() ? 0L : ids.get(0);
    }

    static String toJson(Map<String, Object> scan) {
        return scan == null ? null : JsonUtils.toJsonString(scan);
    }
}
