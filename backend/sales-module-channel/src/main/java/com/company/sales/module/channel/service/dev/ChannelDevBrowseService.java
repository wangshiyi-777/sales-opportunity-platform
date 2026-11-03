package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.dal.mysql.dev.DevRepositoryMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 仓库文件 / 提交 / 分支浏览：全部实时从 Codeup 读，不入库；带 60 秒内存缓存。
 *
 * <p>安全：需要 {@code channel:dev-code:view}；先查一次仓库（套用研发数据权限），拿不到就拒绝；
 * 敏感文件默认打码，看原文需要 {@code channel:dev-code:secret} 并留事件。
 */
@Slf4j
@Service
public class ChannelDevBrowseService {

    private static final long CACHE_TTL_MS = 60_000L;
    private static final int MAX_PREVIEW_BYTES = 512 * 1024;
    private static final int MAX_IMAGE_BYTES = 1024 * 1024;

    /** 敏感文件（文件名匹配就默认打码） */
    private static final Pattern SECRET_FILE = Pattern.compile(
            "(?i)(^|/)(\\.env[^/]*|[^/]*\\.pem|[^/]*\\.key|id_rsa[^/]*|application-prod[^/]*|[^/]*secret[^/]*)$");

    private static final List<String> IMAGE_SUFFIX = List.of("png", "jpg", "jpeg", "gif", "svg", "webp", "bmp", "ico");

    @Resource private DevRepositoryMapper repositoryMapper;
    @Resource private CodeupClient codeupClient;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelDevMirrorService mirrorService;
    @Resource private ChannelDevRunLogService runLogService;
    @Resource private JdbcTemplate jdbcTemplate;

    /** 最多缓存 500 条，写入时顺手清过期项（否则大文件一直占内存） */
    private static final int CACHE_MAX = 500;
    private final Map<String, Cached> cache = new java.util.concurrent.ConcurrentHashMap<>();

    private record Cached(Object value, long expireAt) {
    }

    /** 浏览前先查仓库：套用研发数据权限，拿不到就拒绝（不能拿任意 Codeup 仓库编号直通） */
    private DevRepositoryDO requireVisible(Long repositoryId) {
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw exception(INVALID_REFERENCE);
        }
        return repository;
    }

    /** 从本地副本列出某目录下的一层（git ls-tree 结果按路径前缀切一层） */
    private List<CodeupClient.TreeEntry> treeFromMirror(DevRepositoryDO repository, String ref, String path) {
        List<String> all = mirrorService.listTree(repository, ref);
        if (all.isEmpty()) {
            return List.of();
        }
        String prefix = StrUtil.isBlank(path) ? "" : (path.endsWith("/") ? path : path + "/");
        Map<String, Boolean> entries = new java.util.LinkedHashMap<>();
        for (String item : all) {
            if (!item.startsWith(prefix)) {
                continue;
            }
            String rest = item.substring(prefix.length());
            if (rest.isEmpty()) {
                continue;
            }
            int slash = rest.indexOf('/');
            String name = slash < 0 ? rest : rest.substring(0, slash);
            entries.putIfAbsent(name, slash >= 0);
        }
        List<CodeupClient.TreeEntry> result = new ArrayList<>();
        entries.forEach((name, directory) -> result.add(new CodeupClient.TreeEntry(
                name, prefix + name, Boolean.TRUE.equals(directory))));
        return result;
    }

    /** 从本地副本读文件内容（git show） */
    private Map<String, Object> fileFromMirror(DevRepositoryDO repository, String ref, String path) {
        String content = mirrorService.fileContent(repository, ref, path);
        if (content == null) {
            return null;
        }
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("path", path);
        result.put("ref", ref);
        result.put("exists", true);
        result.put("size", content.length());
        result.put("binary", false);
        result.put("tooLarge", false);
        boolean sensitive = SECRET_FILE.matcher(path).find()
                || !ChannelDevRepoAnalysisService.sanitize(content).equals(content);
        result.put("sensitive", sensitive);
        result.put("content", sensitive ? ChannelDevRepoAnalysisService.sanitize(content) : content);
        return result;
    }

    /**
     * 单行 / 一段文本打码：仓库内容共用的**唯一**打码入口。
     *
     * <p>命中敏感文件名（{@link #SECRET_FILE}：{@code .env*} / {@code *.pem} / {@code *.key} /
     * {@code id_rsa*} / {@code application-prod*} / {@code *secret*}）时整段换成固定提示，绝不返回原文任何片段；
     * 否则按内容特征打码（{@code password=xxx}、{@code "password":"xxx"}、{@code user:pass@}、私钥块等，
     * 规则见 {@link ChannelDevRepoAnalysisService#sanitize(String)}）。
     *
     * <p>{@code repo_read}（整文件，走 {@link #file}）与 {@code repo_grep}（命中行）共用这一套规则，
     * 避免两处打码规则各写一份、日后分叉。
     *
     * @param path 文件路径，用于判断是否敏感文件；可为空
     * @param text 待打码文本；为 {@code null} 时原样返回
     * @return 打码后的文本；敏感文件返回固定提示
     */
    public static String maskLine(String path, String text) {
        if (text == null) {
            return null;
        }
        if (SECRET_FILE.matcher(StrUtil.blankToDefault(path, "")).find()) {
            return "[敏感文件已打码]";
        }
        return ChannelDevRepoAnalysisService.sanitize(text);
    }

    public List<CodeupClient.Branch> branches(Long repositoryId, int page, String search) {
        businessGuard.requirePermission("channel:project-dev:query");
        DevRepositoryDO repository = requireVisible(repositoryId);
        return codeupClient.listBranches(repository.getCodeupRepositoryId(), page, 100, search);
    }

    /** 一级目录（懒加载） */
    @SuppressWarnings("unchecked")
    public List<CodeupClient.TreeEntry> tree(Long repositoryId, String ref, String path) {
        businessGuard.requirePermission("channel:dev-code:view");
        validatePath(path);
        DevRepositoryDO repository = requireVisible(repositoryId);
        // 有本地副本就先读副本（一次 git ls-tree 比一次接口快），没有或失败再退回 Codeup
        if (mirrorService.hasMirror(repository)) {
            List<CodeupClient.TreeEntry> fromMirror = treeFromMirror(repository, ref, path);
            if (!fromMirror.isEmpty()) {
                return fromMirror;
            }
        }
        String key = "tree|" + repositoryId + "|" + ref + "|" + path;
        return (List<CodeupClient.TreeEntry>) cached(key,
                () -> codeupClient.listTreeDirect(repository.getCodeupRepositoryId(), ref, path));
    }

    /** 文件内容（已解码；含是否二进制、是否超限、是否打码） */
    public Map<String, Object> file(Long repositoryId, String ref, String path, boolean raw) {
        businessGuard.requirePermission(raw ? "channel:dev-code:secret" : "channel:dev-code:view");
        validatePath(path);
        DevRepositoryDO repository = requireVisible(repositoryId);
        // 有副本先读副本（git show），大文件/二进制仍走接口判断
        if (mirrorService.hasMirror(repository) && !raw) {
            Map<String, Object> fromMirror = fileFromMirror(repository, ref, path);
            if (fromMirror != null) {
                return fromMirror;
            }
        }
        String key = "file|" + repositoryId + "|" + ref + "|" + path;
        // 按字节读：图片等二进制不会被 UTF-8 破坏。
        // 超过预览上限的不缓存（大文件整份留在内存里会占爆）
        Cached hit = cache.get(key);
        byte[] bytes;
        if (hit != null && hit.expireAt() > System.currentTimeMillis() && hit.value() instanceof byte[] cachedBytes) {
            bytes = cachedBytes;
        } else {
            bytes = codeupClient.getFileBytes(repository.getCodeupRepositoryId(), path, ref);
            if (bytes != null && bytes.length <= MAX_PREVIEW_BYTES) {
                putCache(key, bytes);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("path", path);
        result.put("ref", ref);
        if (bytes == null) {
            result.put("exists", false);
            result.put("message", "文件不存在或读取失败（Codeup 返回 404）");
            return result;
        }
        String content = new String(bytes, StandardCharsets.UTF_8);
        result.put("exists", true);
        result.put("size", bytes.length);
        result.put("binary", isBinary(path, bytes));
        result.put("tooLarge", bytes.length > MAX_PREVIEW_BYTES);
        result.put("image", IMAGE_SUFFIX.contains(suffixOf(path)) && bytes.length <= MAX_IMAGE_BYTES);
        if (Boolean.TRUE.equals(result.get("image")) && !raw) {
            String mime = "svg".equals(suffixOf(path)) ? "image/svg+xml" : "image/" + suffixOf(path);
            result.put("dataUrl", "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes));
        }
        boolean sensitive = SECRET_FILE.matcher(path).find()
                || !ChannelDevRepoAnalysisService.sanitize(content).equals(content);
        result.put("sensitive", sensitive);
        if (raw) {
            // 看原文留事件
            businessGuard.record(repository.getOpportunityId(), "dev_repository", repositoryId, "view_raw_file",
                    null, Map.of("path", StrUtil.maxLength(path, 300)), "查看未打码原文");
            runLogService.op("view_raw")
                    .target("repository", repositoryId, repository.getName())
                    .target("file", null, path)
                    .content("分支", StrUtil.blankToDefault(ref, "默认分支"))
                    .content("路径", path)
                    .success("查看未打码原文（已留痕）");
            result.put("content", content);
        } else if (Boolean.TRUE.equals(result.get("tooLarge")) || Boolean.TRUE.equals(result.get("binary"))) {
            // 大文件/二进制不返回内容（避免整份传回前端）
            result.put("content", null);
        } else {
            result.put("content", sensitive ? ChannelDevRepoAnalysisService.sanitize(content) : content);
        }
        return result;
    }

    public List<CodeupClient.Commit> commitPage(Long repositoryId, String ref, String since, String until, int page) {
        businessGuard.requirePermission("channel:project-dev:query");
        DevRepositoryDO repository = requireVisible(repositoryId);
        return codeupClient.listCommits(repository.getCodeupRepositoryId(), ref,
                StrUtil.isBlank(since) ? null : java.time.LocalDate.parse(since).atStartOfDay(),
                StrUtil.isBlank(until) ? null : java.time.LocalDate.parse(until).atTime(23, 59, 59), page, 20);
    }

    /** 提交详情 + 改了哪些文件（合并提交取第一个父提交；首次提交不展示差异） */
    public Map<String, Object> commit(Long repositoryId, String sha) {
        businessGuard.requirePermission("channel:dev-code:view");
        validateSha(sha);
        DevRepositoryDO repository = requireVisible(repositoryId);
        CodeupClient.CommitDetail detail = codeupClient.getCommit(repository.getCodeupRepositoryId(), sha);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("commit", detail);
        if (detail.parentIds() == null || detail.parentIds().isEmpty()) {
            result.put("files", List.of());
            result.put("message", "首次提交，不展示差异");
            return result;
        }
        String parent = detail.parentIds().get(0);
        List<Map<String, Object>> files = new ArrayList<>();
        for (CodeupClient.DiffFile file : codeupClient.compare(repository.getCodeupRepositoryId(), parent, sha)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("path", file.path());
            item.put("additions", countLines(file.patch(), '+'));
            item.put("deletions", countLines(file.patch(), '-'));
            item.put("sensitive", SECRET_FILE.matcher(file.path()).find());
            files.add(item);
        }
        result.put("files", files);
        return result;
    }

    /** 单个文件的差异（同样打码） */
    public Map<String, Object> commitDiff(Long repositoryId, String sha, String path) {
        businessGuard.requirePermission("channel:dev-code:view");
        validateSha(sha);
        validatePath(path);
        DevRepositoryDO repository = requireVisible(repositoryId);
        CodeupClient.CommitDetail detail = codeupClient.getCommit(repository.getCodeupRepositoryId(), sha);
        String parent = detail.parentIds() == null || detail.parentIds().isEmpty() ? null : detail.parentIds().get(0);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("path", path);
        if (parent == null) {
            result.put("patch", "");
            result.put("message", "首次提交，不展示差异");
            return result;
        }
        for (CodeupClient.DiffFile file : codeupClient.compare(repository.getCodeupRepositoryId(), parent, sha)) {
            if (file.path().equals(path)) {
                // 差异也按内容打码：application.yml 里改的密码不能在差异里露出来
                String sanitized = ChannelDevRepoAnalysisService.sanitize(file.patch());
                boolean sensitive = SECRET_FILE.matcher(path).find() || !sanitized.equals(file.patch());
                result.put("sensitive", sensitive);
                result.put("patch", sanitized);
                return result;
            }
        }
        result.put("patch", "");
        result.put("message", "这个文件没有改动");
        return result;
    }

    /** 回填真实默认分支（仓库列表接口不返回 defaultBranch） */
    public void fillDefaultBranch(DevRepositoryDO repository) {
        try {
            for (CodeupClient.Branch branch : codeupClient.listBranches(repository.getCodeupRepositoryId(), 1, 100, null)) {
                if (Boolean.TRUE.equals(branch.defaultBranch()) && StrUtil.isNotBlank(branch.name())) {
                    jdbcTemplate.update("UPDATE channel_dev_repository SET default_branch=? WHERE tenant_id=? AND id=?",
                            branch.name(), ChannelTenantContext.tenantId(), repository.getId());
                    return;
                }
            }
        } catch (RuntimeException error) {
            log.warn("[fillDefaultBranch][仓库({}) 取默认分支失败：{}]", repository.getId(), error.getMessage());
        }
    }

    private Object cached(String key, java.util.function.Supplier<Object> loader) {
        Cached hit = cache.get(key);
        if (hit != null && hit.expireAt() > System.currentTimeMillis()) {
            return hit.value();
        }
        Object value = loader.get();
        putCache(key, value);
        return value;
    }

    /** 写入缓存（带上限与过期清理） */
    private void putCache(String key, Object value) {
        if (cache.size() >= CACHE_MAX) {
            // 清掉过期项；还满就整个清空（简单可靠，缓存只是加速）
            long now = System.currentTimeMillis();
            cache.entrySet().removeIf(entry -> entry.getValue().expireAt() <= now);
            if (cache.size() >= CACHE_MAX) {
                cache.clear();
            }
        }
        cache.put(key, new Cached(value, System.currentTimeMillis() + CACHE_TTL_MS));
    }

    /** 路径不能穿越：禁止 . 和 ..，避免拼出别的仓库 */
    private static void validatePath(String path) {
        if (StrUtil.isBlank(path)) {
            return;
        }
        for (String segment : path.split("/")) {
            if (".".equals(segment) || "..".equals(segment)) {
                throw new com.company.sales.framework.common.exception.ServiceException(
                        com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE.getCode(),
                        "非法的文件路径");
            }
        }
    }

    /** 提交 sha 只允许十六进制 */
    private static void validateSha(String sha) {
        if (StrUtil.isBlank(sha) || !sha.matches("^[0-9a-fA-F]{7,40}$")) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE.getCode(),
                    "非法的提交编号");
        }
    }

    private static String suffixOf(String path) {
        int index = path.lastIndexOf('.');
        return index < 0 ? "" : path.substring(index + 1).toLowerCase();
    }

    private static boolean isBinary(String path, byte[] bytes) {
        if (IMAGE_SUFFIX.contains(suffixOf(path))) {
            return true;
        }
        for (byte value : bytes) {
            if (value == 0) {
                return true;
            }
        }
        return false;
    }

    private static int countLines(String patch, char prefix) {
        if (StrUtil.isBlank(patch)) {
            return 0;
        }
        int count = 0;
        for (String line : patch.split("\\n")) {
            if (line.startsWith(String.valueOf(prefix)) && !line.startsWith("" + prefix + prefix + prefix)) {
                count++;
            }
        }
        return count;
    }

}
