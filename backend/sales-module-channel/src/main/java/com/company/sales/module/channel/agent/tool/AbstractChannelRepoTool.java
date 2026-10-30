package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;

/**
 * 仓库类只读工具的基类。
 *
 * <p><b>安全</b>：仓库编号只从**运行上下文**取（发起运行时由程序按会话的 {@code contextType/contextId} 填入），
 * **不认模型传的参数**——模型拿不到别的仓库。{@code contextType} 还要对一遍，
 * 只有 {@code channel_repo*} 这类仓库任务才放行。
 */
public abstract class AbstractChannelRepoTool extends AbstractChannelTool {

    /** 仓库类任务的 contextType 前缀 */
    private static final String REPO_CONTEXT_PREFIX = "channel_repo";

    private final ChannelDevRepositoryService repositoryService;

    protected AbstractChannelRepoTool(
            String toolName,
            String displayName,
            String description,
            String parametersSchema,
            ChannelDevRepositoryService repositoryService) {
        super(toolName, displayName, description, parametersSchema, true);
        this.repositoryService = repositoryService;
    }

    /** 当前任务指定的仓库；不是仓库任务、或仓库不存在，直接抛错（execute 会转成工具错误） */
    protected DevRepositoryDO requireRepository() {
        String contextType = businessParam("contextType");
        String contextId = businessParam("contextId");
        if (contextType == null || !contextType.startsWith(REPO_CONTEXT_PREFIX)) {
            throw new IllegalStateException("当前任务不是仓库分析任务，不能用仓库工具");
        }
        if (contextId == null || contextId.isBlank()) {
            throw new IllegalStateException("当前任务没有指定仓库");
        }
        Long repositoryId;
        try {
            repositoryId = Long.parseLong(contextId.trim());
        } catch (NumberFormatException invalid) {
            throw new IllegalStateException("当前任务的仓库编号不合法");
        }
        DevRepositoryDO repository = repositoryService.get(repositoryId);
        if (repository == null) {
            throw new IllegalStateException("仓库不存在或不可见：" + repositoryId);
        }
        return repository;
    }

    /** 读文件时统一用「当前提交」；模型一般不需要自己指定 ref */
    protected String defaultRef(DevRepositoryDO repository,
                                com.company.sales.module.channel.service.dev.ChannelDevMirrorService mirrorService) {
        return mirrorService.resolveRef(repository);
    }
}
