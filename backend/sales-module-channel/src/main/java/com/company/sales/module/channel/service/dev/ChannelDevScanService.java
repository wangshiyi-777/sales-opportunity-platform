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
        }
        scan.put("apis", apis);
        scan.put("apiCount", apis.size());
        scan.put("entities", entities);
        scan.put("permissions", permissions.stream().distinct().limit(200).toList());
        scan.put("permissionCount", permissions.stream().distinct().count());
        scan.put("testFiles", testFiles);
        scan.put("todoCount", todo);
        scan.put("externalDomains", new ArrayList<>(domains));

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
