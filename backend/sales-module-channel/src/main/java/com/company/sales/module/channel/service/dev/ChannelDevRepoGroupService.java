package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepoGroupDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.dal.mysql.dev.DevRepoGroupMapper;
import com.company.sales.module.channel.dal.mysql.dev.DevRepositoryMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 同组仓库：一个项目通常有前端、后端、小程序，把它们认成「一套」，推荐和挂项目时一起处理。
 *
 * <p>满足任一条就算同组：① 同一代码组下、名称去掉常见后缀后相同；② 分析报告的 relatedRepos 互相指到对方。
 */
@Slf4j
@Service
public class ChannelDevRepoGroupService {

    /** 名称里要去掉的常见角色后缀 */
    private static final List<String> ROLE_SUFFIXES = List.of(
            "-web", "-admin", "-ui", "-front", "-frontend", "-h5", "-app", "-mp", "-miniapp", "-mini",
            "-api", "-server", "-service", "-backend", "-gateway", "-back", "-front");

    @Resource private DevRepoGroupMapper groupMapper;
    @Resource private DevRepositoryMapper repositoryMapper;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;

    /** 重算全部仓库的同组关系（同步完、分析完调用；几百个仓库也很快） */
    @Transactional(rollbackFor = Exception.class)
    public int rebuildAll() {
        List<DevRepositoryDO> repositories = repositoryMapper.selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getRemoteDeleted, false));
        int count = 0;
        for (DevRepositoryDO repository : repositories) {
            count += rebuild(repository);
        }
        // 第二条规则：分析报告里的 relatedRepos 必须**互相**指向才算同组（单向提到容易误归）
        Map<String, DevRepositoryDO> byName = new HashMap<>();
        for (DevRepositoryDO repository : repositories) {
            byName.put(repository.getName(), repository);
        }
        Map<Long, java.util.Set<String>> relatedOf = new HashMap<>();
        for (DevRepositoryDO repository : repositories) {
            relatedOf.put(repository.getId(), relatedNamesOf(repository.getId()));
        }
        for (DevRepositoryDO repository : repositories) {
            for (String name : relatedOf.get(repository.getId())) {
                DevRepositoryDO other = byName.get(name);
                // 对方也要提到我，才算一套
                if (other == null || other.getId().equals(repository.getId())
                        || !relatedOf.getOrDefault(other.getId(), java.util.Set.of()).contains(repository.getName())) {
                    continue;
                }
                // 用较小的仓库编号做统一标识，避免每次同步来回改
                Long base = Math.min(repository.getId(), other.getId());
                DevRepositoryDO anchor = repository.getId().equals(base) ? repository : other;
                String baseKey = groupKeyOf(anchor);
                if (baseKey == null) {
                    continue;
                }
                for (DevRepositoryDO member : List.of(repository, other)) {
                    String mine = groupKeyOf(member);
                    if (!baseKey.equals(mine)) {
                        jdbcTemplate.update("DELETE FROM channel_dev_repo_group WHERE tenant_id=? AND repository_id=?",
                                ChannelTenantContext.tenantId(), member.getId());
                        groupMapper.insert(DevRepoGroupDO.builder().repositoryId(member.getId())
                                .groupKey(baseKey).reason("AI 分析互相认为是一套").build());
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /** 这个仓库分析报告里的 relatedRepos */
    private java.util.Set<String> relatedNamesOf(Long repositoryId) {
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT report FROM channel_dev_repo_analysis"
                + " WHERE tenant_id=? AND repository_id=? AND deleted=0 AND status='completed'"
                + " ORDER BY COALESCE(finished_time, create_time) DESC, id DESC LIMIT 1",
                ChannelTenantContext.tenantId(), repositoryId);
        if (rows.isEmpty() || rows.get(0).get("report") == null) {
            return names;
        }
        try {
            var report = com.company.sales.framework.common.util.json.JsonUtils.parseObject(
                    String.valueOf(rows.get(0).get("report")), ChannelDevRepoAnalysisService.Report.class);
            if (report.relatedRepos() != null) {
                names.addAll(report.relatedRepos());
            }
        } catch (RuntimeException error) {
            log.warn("[relatedNamesOf][解析 relatedRepos 失败：{}]", error.getMessage());
        }
        return names;
    }

    /** 重算单个仓库的同组关系 */
    @Transactional(rollbackFor = Exception.class)
    public int rebuild(DevRepositoryDO repository) {
        String key = groupKeyOf(repository);
        if (StrUtil.isBlank(key)) {
            return 0;
        }
        DevRepoGroupDO existing = groupMapper.selectOne(new LambdaQueryWrapperX<DevRepoGroupDO>()
                .eq(DevRepoGroupDO::getRepositoryId, repository.getId()));
        if (existing != null && key.equals(existing.getGroupKey())) {
            return 0;
        }
        jdbcTemplate.update("DELETE FROM channel_dev_repo_group WHERE tenant_id=? AND repository_id=?",
                ChannelTenantContext.tenantId(), repository.getId());
        groupMapper.insert(DevRepoGroupDO.builder().repositoryId(repository.getId()).groupKey(key)
                .reason("同一代码组且名称相近").build());
        return 1;
    }

    /** 同组仓库（含自己） */
    public List<DevRepositoryDO> members(Long repositoryId) {
        DevRepoGroupDO mine = groupMapper.selectOne(new LambdaQueryWrapperX<DevRepoGroupDO>()
                .eq(DevRepoGroupDO::getRepositoryId, repositoryId));
        if (mine == null) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (DevRepoGroupDO item : groupMapper.selectList(new LambdaQueryWrapperX<DevRepoGroupDO>()
                .eq(DevRepoGroupDO::getGroupKey, mine.getGroupKey()))) {
            if (!item.getRepositoryId().equals(repositoryId)) {
                ids.add(item.getRepositoryId());
            }
        }
        return ids.isEmpty() ? List.of() : repositoryMapper.selectByIds(ids);
    }

    public String groupKeyOf(Long repositoryId) {
        DevRepoGroupDO mine = groupMapper.selectOne(new LambdaQueryWrapperX<DevRepoGroupDO>()
                .eq(DevRepoGroupDO::getRepositoryId, repositoryId));
        return mine == null ? null : mine.getGroupKey();
    }

    /** 组标识：代码组路径（去掉最后一段）+ 名称去掉角色后缀 */
    private static String groupKeyOf(DevRepositoryDO repository) {
        String path = StrUtil.blankToDefault(repository.getPathWithNamespace(), "");
        String group = path.contains("/") ? path.substring(0, path.lastIndexOf('/')) : "";
        String name = StrUtil.blankToDefault(repository.getName(), "").toLowerCase();
        String base = name;
        for (String suffix : ROLE_SUFFIXES) {
            if (base.endsWith(suffix) && base.length() > suffix.length()) {
                base = base.substring(0, base.length() - suffix.length());
                break;
            }
        }
        Set<String> parts = new LinkedHashSet<>();
        if (StrUtil.isNotBlank(group)) {
            parts.add(group);
        }
        if (StrUtil.isNotBlank(base)) {
            parts.add(base);
        }
        return parts.isEmpty() ? null : String.join("|", parts);
    }

    /**
     * 一次性算出「每个仓库所在组里已挂的项目 → 同组仓库名」：2 次查询搞定，供批量推荐用。
     * 逐个仓库调 members() 会查几万次库。
     */
    public Map<Long, Map<Long, String>> attachedProjectsByRepository() {
        Map<Long, String> groupOf = new HashMap<>();
        for (DevRepoGroupDO item : groupMapper.selectList(null)) {
            groupOf.put(item.getRepositoryId(), item.getGroupKey());
        }
        Map<String, Map<Long, String>> byGroup = new HashMap<>();
        for (DevRepositoryDO repo : repositoryMapper.selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getRemoteDeleted, false))) {
            String key = groupOf.get(repo.getId());
            if (key == null || repo.getProjectId() == null) {
                continue;
            }
            byGroup.computeIfAbsent(key, item -> new HashMap<>()).putIfAbsent(repo.getProjectId(), repo.getName());
        }
        Map<Long, Map<Long, String>> result = new HashMap<>();
        groupOf.forEach((repositoryId, key) -> result.put(repositoryId, byGroup.getOrDefault(key, Map.of())));
        return result;
    }

    /** 同组里已经挂到某个项目的仓库名（用于推荐理由） */
    public String attachedMemberName(Long repositoryId, Long projectId) {
        for (DevRepositoryDO member : members(repositoryId)) {
            if (projectId.equals(member.getProjectId())) {
                return member.getName();
            }
        }
        return null;
    }

    public DevRepositoryDO require(Long repositoryId) {
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE);
        }
        return repository;
    }

    void touchGuard() {
        businessGuard.hasPermission("channel:project-dev:query");
    }

}
