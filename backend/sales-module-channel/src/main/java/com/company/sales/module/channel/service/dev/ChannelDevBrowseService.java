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
    @Resource private JdbcTemplate jdbcTemplate;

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

    public List<CodeupClient.Branch> branches(Long repositoryId, int page, String search) {
        businessGuard.requirePermission("channel:project-dev:query");
        DevRepositoryDO repository = requireVisible(repositoryId);
        return codeupClient.listBranches(repository.getCodeupRepositoryId(), page, 100, search);
    }

    /** 一级目录（懒加载） */
    @SuppressWarnings("unchecked")
    public List<CodeupClient.TreeEntry> tree(Long repositoryId, String ref, String path) {
        businessGuard.requirePermission("channel:dev-code:view");
        DevRepositoryDO repository = requireVisible(repositoryId);
        String key = "tree|" + repositoryId + "|" + ref + "|" + path;
        return (List<CodeupClient.TreeEntry>) cached(key,
                () -> codeupClient.listTreeDirect(repository.getCodeupRepositoryId(), ref, path));
    }

    /** 文件内容（已解码；含是否二进制、是否超限、是否打码） */
    public Map<String, Object> file(Long repositoryId, String ref, String path, boolean raw) {
        businessGuard.requirePermission(raw ? "channel:dev-code:secret" : "channel:dev-code:view");
        DevRepositoryDO repository = requireVisible(repositoryId);
        String key = "file|" + repositoryId + "|" + ref + "|" + path;
        String content = (String) cached(key, () -> codeupClient.getFile(repository.getCodeupRepositoryId(), ref, path));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("path", path);
        result.put("ref", ref);
        if (content == null) {
            result.put("exists", false);
            result.put("message", "文件不存在或读取失败（Codeup 返回 404）");
            return result;
        }
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        result.put("exists", true);
        result.put("size", bytes.length);
        result.put("binary", isBinary(path, bytes));
        result.put("tooLarge", bytes.length > MAX_PREVIEW_BYTES);
        result.put("image", IMAGE_SUFFIX.contains(suffixOf(path)) && bytes.length <= MAX_IMAGE_BYTES);
        if (Boolean.TRUE.equals(result.get("image")) && !raw) {
            result.put("dataUrl", "data:image/" + suffixOf(path) + ";base64,"
                    + Base64.getEncoder().encodeToString(bytes));
        }
        boolean sensitive = SECRET_FILE.matcher(path).find()
                || !ChannelDevRepoAnalysisService.sanitize(content).equals(content);
        result.put("sensitive", sensitive);
        if (raw) {
            // 看原文留事件
            businessGuard.record(repository.getOpportunityId(), "dev_repository", repositoryId, "view_raw_file",
                    null, Map.of("path", StrUtil.maxLength(path, 300)), "查看未打码原文");
            result.put("content", content);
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
                boolean sensitive = SECRET_FILE.matcher(path).find();
                result.put("sensitive", sensitive);
                result.put("patch", sensitive ? ChannelDevRepoAnalysisService.sanitize(file.patch()) : file.patch());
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
        cache.put(key, new Cached(value, System.currentTimeMillis() + CACHE_TTL_MS));
        return value;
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
