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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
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

    @Resource
    private ChannelDevSettingService settingService;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** 列出组织下的代码库（按最近活动时间倒序） */
    public RepositoryPage listRepositories(int page, int perPage) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories?page=" + page + "&perPage=" + perPage + "&orderBy=last_activity_at";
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

    /** 测试连接：列出第一页，返回能看到几个仓库 */
    public int testConnection() {
        return listRepositories(1, 1).total();
    }

    /** 文件树（递归）；返回最多 limit 条路径 */
    public List<String> listTree(Long repositoryId, String ref, int limit) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/files/tree?type=RECURSIVE"
                + (StrUtil.isBlank(ref) ? "" : "&ref=" + ref);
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

    /** 文件内容；返回的内容通常是 base64，先解码 */
    public String getFile(Long repositoryId, String filePath, String ref) {
        DevSettingDO setting = settingService.required();
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/files/" + filePath
                + (StrUtil.isBlank(ref) ? "" : "?ref=" + ref);
        String body = send(url, setting, "GET").body();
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
        String url = baseUrl(setting) + "/repositories/" + repositoryId + "/commits?perPage=1"
                + (StrUtil.isBlank(ref) ? "" : "&refName=" + ref);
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
        return "https://" + domain + "/oapi/v1/codeup/organizations/" + setting.getOrganizationId();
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

    private static LocalDateTime parseTime(String text) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        try {
            return OffsetDateTime.parse(text).toLocalDateTime();
        } catch (RuntimeException error) {
            try {
                return LocalDateTime.parse(text.replace(' ', 'T'));
            } catch (RuntimeException ignored) {
                return null;
            }
        }
    }

}
