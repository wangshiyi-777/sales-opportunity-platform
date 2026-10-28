package com.company.sales.module.channel.service.dev;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 本地代码副本（裸仓库）：克隆到服务器长期保留，平时只拉增量。
 * 深度分析、文件浏览、提交同步、AI 审查优先读这份副本，没有副本时退回 Codeup 接口。
 *
 * <p>安全：令牌不落盘（GIT_ASKPASS + 环境变量），目录 700，git 用参数数组调用不拼字符串，每条命令都设超时。
 */
@Slf4j
@Service
public class ChannelDevMirrorService {

    /** 默认副本根目录 */
    private static final String DEFAULT_ROOT = "/opt/channel-sales/repos";
    /** 默认上限 15GB；硬上限 18GB（磁盘只有 40GB，数据库、日志、备份要留地方） */
    private static final long DEFAULT_QUOTA_MB = 15 * 1024L;
    private static final long MAX_QUOTA_MB = 18 * 1024L;
    /** 磁盘剩余低于这个就停止所有克隆与拉取 */
    private static final long MIN_FREE_MB = 5 * 1024L;
    /** 单个仓库超过这个大小就不保留副本 */
    private static final long MAX_REPO_MB = 500L;
    /** 只保留最近 6 个月历史 */
    private static final String SHALLOW_SINCE = "6.months";

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDevSettingService settingService;
    @Resource
    private ChannelDevRunLogService runLogService;

    // ------------------------------------------------------------------ 路径

    private String root() {
        DevSettingDO setting = settingService.get();
        String root = setting == null ? null : setting.getMirrorRoot();
        return StrUtil.isBlank(root) ? DEFAULT_ROOT : root;
    }

    private long quotaMb() {
        DevSettingDO setting = settingService.get();
        Long value = setting == null ? null : setting.getMirrorQuotaMb();
        long mb = value == null || value <= 0 ? DEFAULT_QUOTA_MB : value;
        return Math.min(mb, MAX_QUOTA_MB);
    }

    /** 临时副本路径（深度分析待匹配仓库用，用完即删） */
    private final java.util.Map<Long, String> tempPaths = new java.util.concurrent.ConcurrentHashMap<>();

    public String pathOf(DevRepositoryDO repository) {
        String temp = tempPaths.get(repository.getId());
        if (temp != null) {
            return temp;
        }
        return root() + "/" + ChannelTenantContext.tenantId() + "/" + repository.getCodeupRepositoryId() + ".git";
    }

    /** 临时克隆最新一版（--depth 1），分析完立刻删除；不占长期磁盘 */
    public boolean prepareTemp(DevRepositoryDO repository) {
        if (hasMirror(repository) || freeMb() < MIN_FREE_MB) {
            return hasMirror(repository);
        }
        // 临时目录也限总量（方案 2.4：临时克隆 2GB）
        if (tempUsedMb() > 2 * 1024L) {
            log.warn("[prepareTemp][临时副本已超 2GB，暂不克隆]");
            return false;
        }
        String path = root() + "/tmp/" + repository.getId() + ".git";
        FileUtil.del(new File(path));
        FileUtil.mkParentDirs(new File(path));
        try {
            GitResult result = git(new File(root() + "/tmp"), 600, "clone", "--bare", "--depth", "1",
                    cloneUrl(repository), path);
            if (result.exit() != 0) {
                FileUtil.del(new File(path));
                return false;
            }
            tempPaths.put(repository.getId(), path);
            return true;
        } catch (Exception error) {
            FileUtil.del(new File(path));
            return false;
        }
    }

    /** 临时副本总占用（MB） */
    public long tempUsedMb() {
        File dir = new File(root() + "/tmp");
        return dir.exists() ? FileUtil.size(dir) / 1024 / 1024 : 0;
    }

    /** 清掉残留的临时副本（服务启动/兜底 Job 调用） */
    public int clearAllTemp() {
        File dir = new File(root() + "/tmp");
        if (!dir.exists()) {
            return 0;
        }
        int count = tempPaths.size();
        FileUtil.del(dir);
        tempPaths.clear();
        return count;
    }

    /** 删掉临时副本 */
    public void clearTemp(DevRepositoryDO repository) {
        String path = tempPaths.remove(repository.getId());
        if (path != null) {
            FileUtil.del(new File(path));
        }
    }

    /** 磁盘剩余（MB） */
    public long freeMb() {
        File file = new File(root());
        if (!file.exists()) {
            file = new File("/opt");
        }
        return file.getUsableSpace() / 1024 / 1024;
    }

    /** 副本总占用（MB） */
    public long usedMb() {
        Long used = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(mirror_size),0)/1024/1024 FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND mirror_status='ready'", Long.class,
                ChannelTenantContext.tenantId());
        return used == null ? 0 : used;
    }

    /** 有副本且可用 */
    public boolean hasMirror(DevRepositoryDO repository) {
        if (repository == null) {
            return false;
        }
        if (tempPaths.containsKey(repository.getId())) {
            return new File(pathOf(repository), "HEAD").exists();
        }
        if (!"ready".equals(repository.getMirrorStatus())) {
            return false;
        }
        return new File(pathOf(repository), "HEAD").exists();
    }

    // ------------------------------------------------------------------ 克隆 / 拉增量

    /** 克隆（裸仓库，只拉最近 6 个月、跳过 512KB 以上的文件） */
    public boolean clone(DevRepositoryDO repository) {
        if (!"none".equals(repository.getMirrorStatus()) && !"failed".equals(repository.getMirrorStatus())
                && !"evicted".equals(repository.getMirrorStatus())) {
            return false;
        }
        if (freeMb() < MIN_FREE_MB) {
            log.warn("[mirror][磁盘剩余不足 {}MB，暂停克隆]", MIN_FREE_MB);
            return false;
        }
        String path = pathOf(repository);
        File dir = new File(path);
        if (dir.exists()) {
            FileUtil.del(dir);
        }
        FileUtil.mkParentDirs(dir);
        chmod700(dir.getParentFile());
        markCloning(repository);
        long startedMs = System.currentTimeMillis();
        ChannelDevRunLogService.DevLog log = runLogService.op("pull_code")
                .target("repository", repository.getId(), repository.getName())
                .content("方式", "首次克隆")
                .content("范围", "最近 6 个月历史");
        try {
            String url = cloneUrl(repository);
            // Codeup 不支持部分克隆的 filter（会报 filter not supported），只用 shallow-since 控体积
            GitResult result = git(dir.getParentFile(), 600, "clone", "--bare",
                    "--shallow-since=" + SHALLOW_SINCE, url, path);
            if (result.exit() != 0) {
                String error = StrUtil.maxLength(lastLine(result.stderr()), 480);
                fail(repository, error);
                log.fail(error);
                return false;
            }
            long size = sizeOf(dir);
            if (size / 1024 / 1024 > MAX_REPO_MB) {
                FileUtil.del(dir);
                jdbcTemplate.update("UPDATE channel_dev_repository SET mirror_status='too_large', mirror_size=0,"
                        + " mirror_error=? WHERE tenant_id=? AND id=?",
                        "超过 " + MAX_REPO_MB + "MB，只走接口方式", ChannelTenantContext.tenantId(), repository.getId());
                log.partial("仓库过大，只走接口方式", "超过 " + MAX_REPO_MB + "MB");
                return false;
            }
            jdbcTemplate.update("UPDATE channel_dev_repository SET mirror_status='ready', mirror_size=?,"
                            + " mirror_synced_at=NOW(), mirror_error=NULL WHERE tenant_id=? AND id=?",
                    size, ChannelTenantContext.tenantId(), repository.getId());
            log.content("大小", size / 1024 / 1024 + " MB")
                    .content("耗时", (System.currentTimeMillis() - startedMs) / 1000 + " 秒")
                    .success("克隆完成");
            enforceQuota();
            return true;
        } catch (Exception error) {
            fail(repository, StrUtil.maxLength(error.getMessage(), 480));
            log.fail(error.getMessage());
            return false;
        }
    }

    /** 拉增量：先 fetch --prune，再更新大小 */
    public boolean fetch(DevRepositoryDO repository) {
        if (!hasMirror(repository)) {
            return false;
        }
        if (freeMb() < MIN_FREE_MB) {
            log.warn("[mirror][磁盘剩余不足 {}MB，暂停拉取]", MIN_FREE_MB);
            return false;
        }
        String path = pathOf(repository);
        long before = sizeOf(new File(path));
        long startedMs = System.currentTimeMillis();
        ChannelDevRunLogService.DevLog log = runLogService.op("pull_code")
                .target("repository", repository.getId(), repository.getName())
                .content("方式", "增量拉取");
        try {
            GitResult result = git(new File(path), 180, "--git-dir=" + path, "fetch", "--prune",
                    "--shallow-since=" + SHALLOW_SINCE, "origin", "+refs/heads/*:refs/heads/*");
            if (result.exit() != 0) {
                log.fail(StrUtil.maxLength(lastLine(result.stderr()), 480));
                return false;
            }
            long size = sizeOf(new File(path));
            jdbcTemplate.update("UPDATE channel_dev_repository SET mirror_size=?, mirror_synced_at=NOW()"
                    + " WHERE tenant_id=? AND id=?", size, ChannelTenantContext.tenantId(), repository.getId());
            log.content("大小", (before / 1024 / 1024) + " → " + (size / 1024 / 1024) + " MB")
                    .content("耗时", (System.currentTimeMillis() - startedMs) / 1000 + " 秒")
                    .success("增量拉取完成");
            return true;
        } catch (Exception error) {
            log.fail(StrUtil.maxLength(error.getMessage(), 480));
            return false;
        }
    }

    /** 删掉副本（忽略、搁置、归档、解除挂载、Codeup 已删除、磁盘不足时） */
    public void evict(DevRepositoryDO repository, String reason) {
        FileUtil.del(new File(pathOf(repository)));
        jdbcTemplate.update("UPDATE channel_dev_repository SET mirror_status='evicted', mirror_size=0, mirror_error=?"
                + " WHERE tenant_id=? AND id=?", StrUtil.maxLength(reason, 480),
                ChannelTenantContext.tenantId(), repository.getId());
    }

    /** 每周整理：把多次拉增量留下的零散对象重新打包 */
    public int maintenance() {
        int done = 0;
        for (DevRepositoryDO repository : readyRepositories()) {
            try {
                git(new File(pathOf(repository)), 600, "--git-dir=" + pathOf(repository),
                        "maintenance", "run", "--task=gc");
                done++;
            } catch (Exception error) {
                log.warn("[mirror][整理失败：{}]", error.getMessage());
            }
        }
        return done;
    }

    // ------------------------------------------------------------------ 配额与清理

    /** 超出上限：先删 60 天没提交的，再按最近活动从旧到新删 */
    public void enforceQuota() {
        long quota = quotaMb();
        if (usedMb() <= quota) {
            return;
        }
        List<DevRepositoryDO> candidates = jdbcTemplate.query("SELECT * FROM channel_dev_repository"
                        + " WHERE tenant_id=? AND deleted=0 AND mirror_status='ready'"
                        + " ORDER BY (last_activity_at IS NULL), last_activity_at ASC",
                new org.springframework.jdbc.core.BeanPropertyRowMapper<>(DevRepositoryDO.class),
                ChannelTenantContext.tenantId());
        for (DevRepositoryDO repository : candidates) {
            if (usedMb() <= quota) {
                break;
            }
            boolean cold = repository.getLastActivityAt() == null
                    || repository.getLastActivityAt().isBefore(java.time.LocalDateTime.now().minusDays(60));
            // 先删冷的；还不下去再按最旧继续删
            evict(repository, cold ? "60 天没有提交，释放磁盘" : "磁盘副本超出上限，按最旧释放");
            runLogService.op("clean").target("repository", repository.getId(), repository.getName())
                    .content("原因", cold ? "60 天没有提交" : "超出副本上限")
                    .success("删除本地副本，改用接口方式");
        }
    }

    /** 磁盘低于阈值时把全部副本情况标出来（研发设置页标红） */
    public boolean diskLow() {
        return freeMb() < MIN_FREE_MB;
    }

    // ------------------------------------------------------------------ 状态

    public List<DevRepositoryDO> readyRepositories() {
        return jdbcTemplate.query("SELECT * FROM channel_dev_repository WHERE tenant_id=? AND deleted=0"
                        + " AND mirror_status='ready' ORDER BY last_activity_at DESC",
                new org.springframework.jdbc.core.BeanPropertyRowMapper<>(DevRepositoryDO.class),
                ChannelTenantContext.tenantId());
    }

    /** 研发设置页：副本占用、个数、最大的 10 个、失败的仓库 */
    public Map<String, Object> status() {
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("root", root());
        result.put("usedMb", usedMb());
        result.put("quotaMb", quotaMb());
        result.put("freeMb", freeMb());
        result.put("diskLow", diskLow());
        result.put("readyCount", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND mirror_status='ready'", Long.class, tenant));
        result.put("pendingCount", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND mirror_status IN ('none','cloning','evicted')"
                + " AND match_status IN ('matched','internal')", Long.class, tenant));
        result.put("tooLargeCount", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND mirror_status='too_large'", Long.class, tenant));
        result.put("failedCount", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND mirror_status='failed'", Long.class, tenant));
        result.put("top", jdbcTemplate.queryForList("SELECT name, mirror_size FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND mirror_status='ready' ORDER BY mirror_size DESC LIMIT 10", tenant));
        result.put("failed", jdbcTemplate.queryForList("SELECT name, mirror_error FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND mirror_status='failed' ORDER BY id DESC LIMIT 20", tenant));
        List<Map<String, Object>> last = jdbcTemplate.queryForList("SELECT MAX(mirror_synced_at) mx"
                + " FROM channel_dev_repository WHERE tenant_id=? AND deleted=0 AND mirror_status='ready'", tenant);
        result.put("lastSyncedAt", last.isEmpty() ? null : last.get(0).get("mx"));
        return result;
    }

    // ------------------------------------------------------------------ 只读 git 命令（浏览用）

    /** 文件树：git ls-tree -r --name-only <ref> */
    public List<String> listTree(DevRepositoryDO repository, String ref) {
        String resolved = resolveRef(repository, ref);
        GitResult result;
        try {
            result = git(new File(pathOf(repository)), 60, "--git-dir=" + pathOf(repository),
                    "ls-tree", "-r", "--name-only", resolved);
        } catch (Exception error) {
            return List.of();
        }
        if (result.exit() != 0) {
            return List.of();
        }
        List<String> paths = new ArrayList<>();
        for (String line : result.stdout().split("\n")) {
            if (StrUtil.isNotBlank(line)) {
                paths.add(line.trim());
            }
        }
        return paths;
    }

    /** 单个文件内容：git show <ref>:<path> */
    public String fileContent(DevRepositoryDO repository, String ref, String path) {
        String resolved = resolveRef(repository, ref);
        try {
            GitResult result = git(new File(pathOf(repository)), 60, "--git-dir=" + pathOf(repository),
                    "show", resolved + ":" + path);
            return result.exit() == 0 ? result.stdout() : null;
        } catch (Exception error) {
            return null;
        }
    }

    /** 提交列表：git log --format=... */
    public List<Map<String, Object>> commits(DevRepositoryDO repository, String ref, int limit, int skip) {
        List<Map<String, Object>> list = new ArrayList<>();
        String resolved = resolveRef(repository, ref);
        GitResult result;
        try {
            result = git(new File(pathOf(repository)), 60, "--git-dir=" + pathOf(repository),
                    "log", "--format=%H%x1f%an%x1f%aI%x1f%s", "-n", String.valueOf(limit),
                    "--skip=" + skip, resolved);
        } catch (Exception error) {
            return list;
        }
        if (result.exit() != 0) {
            return list;
        }
        for (String line : result.stdout().split("\n")) {
            String[] parts = line.split("\u001f");
            if (parts.length >= 4) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("sha", parts[0]);
                item.put("authorName", parts[1]);
                item.put("committedAt", parts[2]);
                item.put("message", parts[3]);
                list.add(item);
            }
        }
        return list;
    }

    /** 提交列表（读 git）：先拉增量再 git log，彻底避免「后推送的旧提交会漏掉」 */
    public List<CodeupClient.Commit> gitLog(DevRepositoryDO repository, String ref, java.time.LocalDateTime since,
                                            int limit) {
        if (!hasMirror(repository)) {
            return null;
        }
        String resolved = resolveRef(repository, ref);
        // 先拉增量；拉不到也用现有副本继续读
        fetch(repository);
        List<String> args = new ArrayList<>(List.of("--git-dir=" + pathOf(repository), "log",
                "--format=%H%x1f%an%x1f%ae%x1f%aI%x1f%s", "-n", String.valueOf(limit)));
        if (since != null) {
            args.add("--since=" + since.atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime());
        }
        args.add(resolved);
        GitResult result;
        try {
            result = git(new File(pathOf(repository)), 60, args.toArray(new String[0]));
        } catch (Exception error) {
            return null;
        }
        if (result.exit() != 0) {
            return null;
        }
        List<CodeupClient.Commit> list = new ArrayList<>();
        for (String line : result.stdout().split("\n")) {
            String[] parts = line.split("\u001f");
            if (parts.length >= 5) {
                list.add(new CodeupClient.Commit(parts[0], parts[4], parts[1], parts[2],
                        java.time.OffsetDateTime.parse(parts[3]).atZoneSameInstant(java.time.ZoneId.systemDefault())
                                .toLocalDateTime(),
                        repository.getWebUrl() == null ? null : repository.getWebUrl() + "/commit/" + parts[0]));
            }
        }
        return list;
    }

    /** 增量分析用：两个提交之间改了哪些文件（based_sha 为空则全量） */
    public java.util.Set<String> changedFiles(DevRepositoryDO repository, String fromSha, String toRef) {
        if (StrUtil.isBlank(fromSha)) {
            return null;
        }
        try {
            GitResult result = git(new File(pathOf(repository)), 60, "--git-dir=" + pathOf(repository),
                    "diff", "--name-only", fromSha, resolveRef(repository, toRef));
            if (result.exit() != 0) {
                return null;
            }
            java.util.Set<String> changed = new java.util.LinkedHashSet<>();
            for (String line : result.stdout().split("\n")) {
                if (StrUtil.isNotBlank(line)) {
                    changed.add(line.trim());
                }
            }
            return changed;
        } catch (Exception error) {
            return null;
        }
    }

    private String resolveRef(DevRepositoryDO repository, String ref) {
        String value = StrUtil.blankToDefault(ref, "HEAD").trim();
        // 防注入：git 会把 --xxx 当成参数（如 --output=/path 可写任意文件），必须校验
        if (value.startsWith("-") || !value.matches("[A-Za-z0-9._/\\-]{1,200}")) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(), "分支名不合法");
        }
        return value;
    }

    // ------------------------------------------------------------------ git 执行

    private String cloneUrl(DevRepositoryDO repository) {
        // 域名固定 codeup.aliyun.com；令牌不进 URL，走 GIT_ASKPASS
        return "https://codeup.aliyun.com/" + repository.getPathWithNamespace() + ".git";
    }

    private record GitResult(int exit, String stdout, String stderr) {
    }

    private static String lastLine(String text) {
        if (StrUtil.isBlank(text)) {
            return "";
        }
        String[] lines = text.trim().split("\n");
        return lines[lines.length - 1];
    }

    /** 执行 git：参数数组调用，不拼字符串；令牌走 GIT_ASKPASS，不落盘、不进命令行 */
    private GitResult git(File workdir, int timeoutSeconds, String... args) throws IOException, InterruptedException {
        DevSettingDO setting = settingService.get();
        String token = StrUtil.isBlank(setting.getToken()) ? null : settingService.decryptedToken(setting);
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workdir);
        builder.redirectErrorStream(false);
        builder.environment().put("GIT_TERMINAL_PROMPT", "0");
        builder.environment().put("GIT_CONFIG_NOSYSTEM", "1");
        Path askpass = null;
        if (StrUtil.isNotBlank(token)) {
            askpass = Files.createTempFile("dev-askpass", ".sh");
            Files.writeString(askpass, "#!/bin/sh\ncase \"$1\" in *Username*) echo oauth2;; *) echo \"$DEV_GIT_TOKEN\";; esac\n",
                    StandardCharsets.UTF_8);
            Files.setPosixFilePermissions(askpass, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_EXECUTE));
            builder.environment().put("GIT_ASKPASS", askpass.toString());
            builder.environment().put("DEV_GIT_TOKEN", token);
        }
        Process process = builder.start();
        StringBuilder out = new StringBuilder();
        StringBuilder err = new StringBuilder();
        Thread outReader = new Thread(() -> readAll(process.getInputStream(), out));
        Thread errReader = new Thread(() -> readAll(process.getErrorStream(), err));
        outReader.start();
        errReader.start();
        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        if (!finished) {
            // 只杀主进程不够：git-remote-https 这类子进程可能还在占网络和磁盘
            process.descendants().forEach(java.lang.ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            outReader.join(2000);
            errReader.join(2000);
            if (askpass != null) {
                Files.deleteIfExists(askpass);
            }
            throw new IOException("git 超时（" + timeoutSeconds + " 秒）");
        }
        outReader.join(2000);
        errReader.join(2000);
        if (askpass != null) {
            Files.deleteIfExists(askpass);
        }
        return new GitResult(process.exitValue(), out.toString(), err.toString());
    }

    private static void readAll(java.io.InputStream stream, StringBuilder sink) {
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sink.append(line).append('\n');
            }
        } catch (IOException error) {
            // 进程被强杀时读流会报错，忽略
        }
    }

    // ------------------------------------------------------------------ 内部

    private void markCloning(DevRepositoryDO repository) {
        jdbcTemplate.update("UPDATE channel_dev_repository SET mirror_status='cloning', mirror_error=NULL"
                + " WHERE tenant_id=? AND id=?", ChannelTenantContext.tenantId(), repository.getId());
    }

    private void fail(DevRepositoryDO repository, String error) {
        jdbcTemplate.update("UPDATE channel_dev_repository SET mirror_status='failed', mirror_error=?"
                + " WHERE tenant_id=? AND id=?", error, ChannelTenantContext.tenantId(), repository.getId());
    }

    private static long sizeOf(File dir) {
        if (!dir.exists()) {
            return 0;
        }
        return FileUtil.size(dir);
    }

    private static void chmod700(File dir) {
        try {
            Files.setPosixFilePermissions(dir.toPath(), Set.of(
                    PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        } catch (Exception error) {
            log.warn("[mirror][目录权限设置失败：{}]", error.getMessage());
        }
    }
}
