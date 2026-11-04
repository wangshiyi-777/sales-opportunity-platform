package com.company.sales.module.agent.service.ai;

import com.company.sales.module.agent.controller.ai.vo.AvailableModelGroupVO;
import com.company.sales.module.agent.controller.ai.vo.AvailableModelsRespVO;
import com.company.sales.module.agent.controller.ai.vo.RemoteModelVO;
import com.company.sales.module.agent.entity.ai.ApiConfig;
import com.company.sales.module.agent.service.ai.provider.AiProviderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 全局模型选择器：一次性拉取所有启用接入配置下的可用模型。
 * <p>
 * 按 configId 在内存中缓存拉取结果（TTL 10 分钟），支持 refresh 强制刷新；
 * 单个供应商拉取失败不影响其它分组。
 */
@Service
@RequiredArgsConstructor
public class AvailableModelService {

    /** 缓存有效期：10 分钟 */
    private static final long CACHE_TTL_MILLIS = 10 * 60 * 1000L;

    /** 错误信息截断长度 */
    private static final int MAX_ERROR_LENGTH = 200;

    private final ApiConfigService apiConfigService;
    private final AiProviderService aiProviderService;

    /** configId -> 该配置的模型拉取缓存 */
    private final ConcurrentHashMap<Long, CacheEntry> modelCache = new ConcurrentHashMap<>();

    public AvailableModelsRespVO listAvailableModels(boolean refresh) {
        List<ApiConfig> configs = apiConfigService.getEnabledList();
        List<AvailableModelGroupVO> groups = new ArrayList<>(configs.size());
        for (ApiConfig config : configs) {
            groups.add(buildGroup(config, refresh));
        }
        AvailableModelsRespVO resp = new AvailableModelsRespVO();
        resp.setGroups(groups);
        return resp;
    }

    /** 接入配置改了（密钥 / 地址 / 状态 / 删除）时清掉它的缓存，下次请求重新拉。 */
    public void invalidate(Long configId) {
        if (configId != null) {
            modelCache.remove(configId);
        }
    }

    private AvailableModelGroupVO buildGroup(ApiConfig config, boolean refresh) {        AvailableModelGroupVO group = new AvailableModelGroupVO();
        group.setConfigId(config.getId());
        group.setConfigName(config.getName());
        group.setPlatform(config.getPlatform());
        group.setApiUrl(config.getApiUrl());
        try {
            group.setModels(loadModels(config.getId(), refresh));
            group.setOk(true);
            group.setError(null);
        } catch (Exception ex) {
            // 单个供应商失败不影响其它分组
            group.setOk(false);
            group.setError(truncateError(ex));
            group.setModels(List.of());
        }
        return group;
    }

    private List<RemoteModelVO> loadModels(Long configId, boolean refresh) {
        if (refresh) {
            modelCache.remove(configId);
        } else {
            CacheEntry cached = modelCache.get(configId);
            if (cached != null && System.currentTimeMillis() - cached.timestamp() < CACHE_TTL_MILLIS) {
                return cached.models();
            }
        }
        List<RemoteModelVO> models = aiProviderService.listRemoteModels(configId);
        List<RemoteModelVO> result = models != null ? models : List.of();
        // 只缓存成功结果，失败不缓存，便于下次自动重试
        modelCache.put(configId, new CacheEntry(System.currentTimeMillis(), result));
        return result;
    }

    private static String truncateError(Throwable ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            Throwable cause = ex.getCause();
            message = cause != null ? cause.getMessage() : null;
        }
        if (message == null || message.isBlank()) {
            message = ex.getClass().getSimpleName();
        }
        message = message.replaceAll("\\s+", " ").trim();
        if (message.length() <= MAX_ERROR_LENGTH) {
            return message;
        }
        return message.substring(0, MAX_ERROR_LENGTH) + "…";
    }

    private record CacheEntry(long timestamp, List<RemoteModelVO> models) {
    }
}
