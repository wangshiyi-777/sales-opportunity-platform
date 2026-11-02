package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO;
import tools.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Codeup（云效）OpenAPI 客户端：只读，中心版路径一律带组织 ID。
 *
 * <p>路径：{@code /oapi/v1/codeup/organizations/{organizationId}/...}；令牌只读即可（读代码库、提交、合并请求、差异）。
 */
@Slf4j
@Component
public class CodeupClient {

    /** 代码库（只取用得到的字段） */
    public record Repository(Long id, String name, String pathWithNamespace, String description,
                             String webUrl, String defaultBranch, String visibility,
                             Boolean archived, LocalDateTime lastActivityAt) {
    }

    /** 一页代码库；翻页用 x-total-pages / x-next-page */
    public record RepositoryPage(List<Repository> repositories, int page, int totalPages, int total) {
    }

    /** Codeup 返回的是 UTC，库里统一存东八区 */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter UTC_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    @Resource
    private ChannelDevSettingService settingService;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** 列出组织下的代码库（按最近活动时间倒序） */
    public RepositoryPage listRepositories(int page, int perPage) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories?page=" + page + "&perPage=" + perPage
                + "&orderBy=last_activity_at&sort=desc";
        HttpResponse<String> response = send(url, setting, "GET");
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("Codeup 返回 " + response.statusCode() + "：" + StrUtil.maxLength(response.body(), 200));
        }
        JsonNode root = JsonUtils.parseTree(response.body());
        JsonNode array = root.isArray() ? root : root.path("result");
        List<Repository> repositories = new ArrayList<>();
        if (array.isArray()) {
            for (JsonNode node : array) {
                repositories.add(toRepository(node));
            }
        }
        int totalPages = headerInt(response, "x-total-pages", 1);
        int total = headerInt(response, "x-total", repositories.size());
        return new RepositoryPage(repositories, page, totalPages, total);
    }

    /** 提交（只取用得到的字段） */
    public record Commit(String sha, String message, String authorName, String authorEmail,
                         LocalDateTime committedAt, String webUrl) {
    }

    /** 合并请求 */
    public record ChangeRequest(Long crId, String title, String sourceBranch, String targetBranch, String state,
                                String authorName, String authorEmail, String headSha, String baseSha, String webUrl,
                                LocalDateTime createdAt, LocalDateTime updatedAt, LocalDateTime mergedAt) {
    }

    /** 列出提交；since 为空表示不限（东八区本地时间，内部转成 Codeup 要的 UTC ISO8601） */
    public List<Commit> listCommits(Long repositoryId, String ref, LocalDateTime since, int limit) {
        return listCommits(repositoryId, ref, since, null, 1, limit);
    }

    /** 列出提交（支持分页与时间范围，实时从 Codeup 取） */
    public List<Commit> listCommits(Long repositoryId, String ref, LocalDateTime since, LocalDateTime until,
                                    int page, int limit) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/commits?perPage=" + limit
                + "&page=" + page + "&refName=" + encode(defaultRef(ref))
                + (since == null ? "" : "&since=" + encode(toUtcIso(since)))
                + (until == null ? "" : "&until=" + encode(toUtcIso(until)));
        List<Commit> commits = new ArrayList<>();
        for (JsonNode node : arrayOf(send(url, setting, "GET"))) {
            String sha = node.path("id").asString(null);
            if (StrUtil.isBlank(sha)) {
                continue;
            }
            String message = node.path("message").asString(null);
            if (StrUtil.isBlank(message)) {
                message = node.path("title").asString(null);
            }
            commits.add(new Commit(sha, StrUtil.maxLength(message, 1000),
                    firstText(node, "authorName", "author_name"),
                    firstText(node, "authorEmail", "author_email"),
                    parseTime(firstText(node, "committedDate", "committed_date", "authoredDate", "createdAt")),
                    firstText(node, "webUrl", "web_url")));
            if (commits.size() >= limit) {
                break;
            }
        }
        return commits;
    }

    /**
     * 列出合并请求：官方是组织级路径 + projectIds 过滤（不是 /repositories/{id}/changeRequests），
     * 且 state 只接受 opened/merged/closed，不传就是全部。
     */
    public List<ChangeRequest> listChangeRequests(Long repositoryId, int limit) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/changeRequests?projectIds=" + repositoryId + "&perPage=" + limit;
        HttpResponse<String> response = send(url, setting, "GET");
        if (log.isDebugEnabled()) {
            // 冒烟用：打一次真实返回，方便核对字段名（localId / state / sourceBranch 等）
            log.debug("[listChangeRequests][{} 返回样例：{}]", url, StrUtil.maxLength(response.body(), 1500));
        }
        List<ChangeRequest> requests = new ArrayList<>();
        for (JsonNode node : arrayOf(response)) {
            Long crId = node.path("localId").isMissingNode() || node.path("localId").isNull()
                    ? node.path("iid").asLong(node.path("id").asLong()) : node.path("localId").asLong();
            if (crId == null || crId == 0) {
                continue;
            }
            JsonNode author = node.path("author");
            // 列表里没有 head sha（只有合并后才有 mergedRevision）：留空，由调用方按源分支取
            requests.add(new ChangeRequest(crId, StrUtil.maxLength(firstText(node, "title"), 500),
                    firstText(node, "sourceBranch", "source_branch"), firstText(node, "targetBranch", "target_branch"),
                    firstText(node, "state"), firstText(author, "name"), firstText(author, "email"),
                    firstText(node, "mergedRevision", "merged_revision"), null,
                    firstText(node, "webUrl", "web_url", "detailUrl"),
                    parseTime(firstText(node, "createdAt", "created_at")),
                    parseTime(firstText(node, "updatedAt", "updated_at")),
                    parseTime(firstText(node, "mergedAt", "merged_at"))));
            if (requests.size() >= limit) {
                break;
            }
        }
        return requests;
    }

    private static String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.path(field);
            if (value != null && !value.isMissingNode() && !value.isNull()) {
                String text = value.asString(null);
                if (StrUtil.isNotBlank(text)) {
                    return text;
                }
            }
        }
        return null;
    }

    /** 两个版本之间的文件差异 */
    public record DiffFile(String path, String patch) {
    }

    /** 某个分支最新一次提交的 sha（合并请求列表里没有 head sha，用它代替） */
    public String branchHeadSha(Long repositoryId, String branch) {
        if (StrUtil.isBlank(branch)) {
            return "";
        }
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/commits?refName=" + encode(defaultRef(branch))
                + "&perPage=1";
        JsonNode array = arrayOf(send(url, setting, "GET"));
        return array.isEmpty() ? "" : StrUtil.blankToDefault(array.get(0).path("id").asString(null), "");
    }

    /** 分支（只取用得到的字段） */
    public record Branch(String name, Boolean defaultBranch, Boolean protect, String commitId,
                         String commitMessage, String commitAuthor, LocalDateTime committedDate) {
    }

    /** 目录项 */
    public record TreeEntry(String path, String name, boolean directory) {
    }

    /** 提交详情 */
    public record CommitDetail(String sha, String message, String authorName, String authorEmail,
                               String committerName, LocalDateTime committedAt, Integer additions,
                               Integer deletions, List<String> parentIds) {
    }

    /** 分支列表 */
    public List<Branch> listBranches(Long repositoryId, int page, int perPage, String search) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/branches?page=" + page
                + "&perPage=" + perPage + "&sort=updated_desc"
                + (StrUtil.isBlank(search) ? "" : "&search=" + encode(search));
        JsonNode array = arrayOf(send(url, setting, "GET"));
        List<Branch> branches = new ArrayList<>();
        for (JsonNode node : array) {
            JsonNode commit = node.path("commit");
            branches.add(new Branch(node.path("name").asString(null),
                    node.path("defaultBranch").asBoolean(false), node.path("protected").asBoolean(false),
                    commit.path("id").asString(null), commit.path("message").asString(null),
                    commit.path("authorName").asString(null),
                    parseTime(commit.path("committedDate").asString(null))));
            if (branches.size() >= perPage) {
                break;
            }
        }
        return branches;
    }

    /** 一级目录（逐级懒加载，不递归） */
    public List<TreeEntry> listTreeDirect(Long repositoryId, String ref, String path) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/files/tree?ref=" + encode(defaultRef(ref))
                + "&type=DIRECT" + (StrUtil.isBlank(path) ? "" : "&path=" + encodePath(path));
        JsonNode array = arrayOf(send(url, setting, "GET"));
        List<TreeEntry> entries = new ArrayList<>();
        for (JsonNode node : array) {
            String entryPath = node.isString() ? node.asString() : node.path("path").asString(null);
            if (StrUtil.isBlank(entryPath)) {
                continue;
            }
            String name = entryPath.endsWith("/") ? entryPath.substring(0, entryPath.length() - 1) : entryPath;
            name = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;
            entries.add(new TreeEntry(entryPath, name, entryPath.endsWith("/") || node.path("type").asString("")
                    .equalsIgnoreCase("tree")));
        }
        return entries;
    }

    /** 提交详情（含增删行数、父提交） */
    public CommitDetail getCommit(Long repositoryId, String sha) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/commits/" + encode(sha);
        JsonNode node = JsonUtils.parseTree(send(url, setting, "GET").body());
        if (!node.isObject()) {
            throw new IllegalStateException("提交不存在：" + sha);
        }
        List<String> parents = new ArrayList<>();
        for (JsonNode parent : node.path("parentIds")) {
            parents.add(parent.asString(null));
        }
        JsonNode stats = node.path("stats");
        return new CommitDetail(node.path("id").asString(sha), node.path("message").asString(null),
                firstText(node, "authorName", "author_name"), firstText(node, "authorEmail", "author_email"),
                firstText(node, "committerName", "committer_name"),
                parseTime(firstText(node, "committedDate", "committed_date")),
                stats.path("additions").asInt(0), stats.path("deletions").asInt(0), parents);
    }

    /** 取 from..to 的差异（传分支名或 sha 都行） */
    public List<DiffFile> compare(Long repositoryId, String from, String to) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/compares?from=" + from + "&to=" + to;
        JsonNode root = JsonUtils.parseTree(send(url, setting, "GET").body());
        JsonNode array = root.path("diffs");
        if (!array.isArray()) {
            array = root.path("result").path("diffs");
        }
        if (!array.isArray()) {
            array = root.path("value");
        }
        List<DiffFile> files = new ArrayList<>();
        if (array.isArray()) {
            for (JsonNode node : array) {
                String path = firstText(node, "newPath", "new_path", "path");
                String patch = firstText(node, "diff", "patch");
                if (StrUtil.isNotBlank(path)) {
                    files.add(new DiffFile(path, patch == null ? "" : patch));
                }
            }
        }
        return files;
    }

    /** 测试连接：列出第一页，返回能看到几个仓库（用已保存的配置） */
    public int testConnection() {
        return listRepositories(1, 1).total();
    }

    /**
     * 测试连接（用页面上刚填的值，不必先保存）：把填的值临时组一份配置去调一次。
     */
    public int testConnection(String domain, String organizationId, String token) {
        DevSettingDO setting = DevSettingDO.builder()
                .domain(StrUtil.blankToDefault(domain, "openapi-rdc.aliyuncs.com"))
                .organizationId(organizationId).token(token).build();
        if (StrUtil.isBlank(setting.getOrganizationId()) || StrUtil.isBlank(setting.getToken())) {
            throw new IllegalStateException("请先填写组织 ID 和个人访问令牌");
        }
        String url = baseUrl(setting) + "/repositories?page=1&perPage=1&orderBy=last_activity_at&sort=desc";
        HttpResponse<String> response = send(url, setting, "GET");
        if (response.statusCode() == 401 || response.statusCode() == 403) {
            throw new IllegalStateException("令牌无效或没有代码库读取权限（HTTP " + response.statusCode() + "）");
        }
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("Codeup 返回 HTTP " + response.statusCode() + "："
                    + StrUtil.maxLength(response.body(), 200));
        }
        return headerInt(response, "x-total", 0);
    }

    /** 文件树（递归）；返回最多 limit 条路径 */
    public List<String> listTree(Long repositoryId, String ref, int limit) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/files/tree?type=RECURSIVE"
                + "&ref=" + encode(defaultRef(ref));
        JsonNode array = arrayOf(send(url, setting, "GET"));
        List<String> paths = new ArrayList<>();
        for (JsonNode node : array) {
            String path = node.isString() ? node.asString() : node.path("path").asString(null);
            if (StrUtil.isNotBlank(path)) {
                paths.add(path);
            }
            if (paths.size() >= limit) {
                break;
            }
        }
        return paths;
    }

    /** 文件原始字节（图片等二进制不能被 UTF-8 转换破坏） */
    public byte[] getFileBytes(Long repositoryId, String filePath, String ref) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/files/" + encodeFilePath(filePath)
                + "?ref=" + encode(defaultRef(ref));
        HttpResponse<String> response = send(url, setting, "GET");
        if (response.statusCode() >= 400) {
            log.warn("[CodeupClient][读文件失败 {}：{} {}]", filePath, response.statusCode(),
                    StrUtil.maxLength(response.body(), 200));
            return null;
        }
        String body = response.body();
        if (StrUtil.isBlank(body)) {
            return null;
        }
        try {
            JsonNode root = JsonUtils.parseTree(body);
            String content = root.path("content").asString(null);
            if (StrUtil.isBlank(content)) {
                content = root.path("data").path("content").asString(null);
            }
            if (StrUtil.isNotBlank(content)) {
                return Base64.getMimeDecoder().decode(content);
            }
            if (root.isString()) {
                return root.asString().getBytes(StandardCharsets.UTF_8);
            }
        } catch (RuntimeException ignored) {
            // 不是 JSON：当纯文本
        }
        return body.getBytes(StandardCharsets.UTF_8);
    }

    /** 文件内容；返回的内容通常是 base64，先解码 */
    public String getFile(Long repositoryId, String filePath, String ref) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/files/" + encodeFilePath(filePath)
                + "?ref=" + encode(defaultRef(ref));
        HttpResponse<String> response = send(url, setting, "GET");
        if (response.statusCode() >= 400) {
            log.warn("[CodeupClient][读文件失败 {}：{} {}]", filePath, response.statusCode(),
                    StrUtil.maxLength(response.body(), 120));
            return null;
        }
        String body = response.body();
        if (StrUtil.isBlank(body)) {
            return null;
        }
        try {
            JsonNode root = JsonUtils.parseTree(body);
            String content = root.path("content").asString(null);
            if (StrUtil.isBlank(content)) {
                content = root.path("data").path("content").asString(null);
            }
            if (StrUtil.isNotBlank(content)) {
                return new String(Base64.getMimeDecoder().decode(content), StandardCharsets.UTF_8);
            }
            if (root.isString()) {
                return root.asString();
            }
        } catch (RuntimeException ignored) {
            // 不是 JSON：直接当纯文本
        }
        return body;
    }

    /** 最近提交说明（只取说明，看活跃度和最近在做什么） */
    public List<String> recentCommits(Long repositoryId, String ref, int limit) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/commits?perPage=" + limit
                + (StrUtil.isBlank(ref) ? "" : "&refName=" + ref);
        JsonNode array = arrayOf(send(url, setting, "GET"));
        List<String> messages = new ArrayList<>();
        for (JsonNode node : array) {
            String message = node.path("message").asString(null);
            if (StrUtil.isBlank(message)) {
                message = node.path("title").asString(null);
            }
            if (StrUtil.isNotBlank(message)) {
                messages.add(StrUtil.maxLength(message.replaceAll("\\s+", " ").trim(), 200));
            }
            if (messages.size() >= limit) {
                break;
            }
        }
        return messages;
    }

    /** 默认分支最近一次提交的 sha（分析版本用；取不到返回空串） */
    public String headSha(Long repositoryId, String ref) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/commits?perPage=1&refName="
                + encode(defaultRef(ref));
        JsonNode array = arrayOf(send(url, setting, "GET"));
        if (array.isEmpty()) {
            return "";
        }
        return StrUtil.blankToDefault(array.get(0).path("id").asString(null), "");
    }

    /** 兼容「直接是数组」和「{value:[...]} / {result:[...]}」两种返回 */
    private JsonNode arrayOf(HttpResponse<String> response) {
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("Codeup 返回 " + response.statusCode() + "：" + StrUtil.maxLength(response.body(), 200));
        }
        JsonNode root = JsonUtils.parseTree(response.body());
        if (root.isArray()) {
            return root;
        }
        for (String field : new String[]{"value", "result", "data"}) {
            JsonNode node = root.path(field);
            if (node.isArray()) {
                return node;
            }
        }
        return root.path("value");
    }

    private Repository toRepository(JsonNode node) {
        return new Repository(
                node.path("id").asLong(),
                node.path("name").asText(null),
                node.path("pathWithNamespace").asText(null),
                node.path("description").asText(null),
                node.path("webUrl").asText(null),
                node.path("defaultBranch").asText(null),
                node.path("visibility").asText(null),
                node.path("archived").asBoolean(false),
                parseTime(node.path("lastActivityAt").asText(null)));
    }

    private String baseUrl(DevSettingDO setting) {
        String domain = StrUtil.blankToDefault(setting.getDomain(), "openapi-rdc.aliyuncs.com");
        return "https://" + domain + "/oapi/v1/codeup/organizations/" + encode(setting.getOrganizationId());
    }

    private HttpResponse<String> send(String url, DevSettingDO setting, String method) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("x-yunxiao-token", StrUtil.blankToDefault(settingService.decryptedToken(setting), ""))
                .header("Accept", "application/json")
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception error) {
            throw new IllegalStateException("请求 Codeup 失败：" + error.getMessage());
        }
    }

    private static int headerInt(HttpResponse<String> response, String name, int fallback) {
        return response.headers().firstValue(name).map(value -> {
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException error) {
                return fallback;
            }
        }).orElse(fallback);
    }

    /** Codeup 返回 UTC（带 Z 或 +00:00）：统一转东八区；不带时区的按北京时间 */
    private static LocalDateTime parseTime(String text) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        String value = text.trim();
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(ZONE).toLocalDateTime();
        } catch (RuntimeException ignored) {
            // 继续尝试其他写法
        }
        try {
            return Instant.parse(value).atZone(ZONE).toLocalDateTime();
        } catch (RuntimeException ignored) {
            // 继续
        }
        try {
            return LocalDateTime.parse(value.replace(' ', 'T'));
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /**
     * Codeup 的 refName 是必填的，而仓库列表接口不返回 defaultBranch：
     * 不知道分支时用 HEAD（实测等价于默认分支最新提交）。
     */
    private static String defaultRef(String ref) {
        return StrUtil.isBlank(ref) ? "HEAD" : ref;
    }

    /** 东八区本地时间 → Codeup 要的 UTC ISO8601（2026-10-26T06:00:00Z） */
    static String toUtcIso(LocalDateTime local) {
        return local.atZone(ZONE).withZoneSameInstant(ZoneOffset.UTC).format(UTC_FORMAT);
    }

    /** 路径按段编码：中文、空格不会直接把请求打崩，斜杠保留 */
    static String encodePath(String path) {
        StringBuilder encoded = new StringBuilder();
        for (String segment : StrUtil.blankToDefault(path, "").split("/", -1)) {
            if (encoded.length() > 0) {
                encoded.append('/');
            }
            encoded.append(encode(segment));
        }
        return encoded.toString();
    }

    /**
     * 文件路径作为**路径参数**时的编码：Codeup 的「查询文件内容」要求整个路径 URL 编码
     * （官方示例 {@code src%2Fmain.java}），斜杠也要编成 {@code %2F}。
     * 不编码的话 {@code /files/src/lib/jwt.ts} 会被当成不存在的路由，一律 404。
     */
    static String encodeFilePath(String path) {
        return encode(StrUtil.blankToDefault(path, ""));
    }

    private static String encode(String value) {
        return URLEncoder.encode(StrUtil.blankToDefault(value, ""), StandardCharsets.UTF_8).replace("+", "%20");
    }

}
