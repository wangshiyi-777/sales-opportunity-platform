package com.company.sales.module.agent.service.ai.catalog;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 模型能力目录（models.dev）。
 *
 * <p>数据源 {@code https://models.dev/api.json}，解析成 {@code modelId → ModelCapability}
 * 的内存缓存，TTL 24 小时；lookup 时若已过期就在后台线程刷新，本次调用继续用现有快照，
 * 因此刷新永远不会阻塞「拉取模型」请求。
 *
 * <p>任何网络/解析失败都不会向上抛异常：启动时先加载内置兜底目录
 * {@code classpath:model-catalog/fallback.json}，远端不可用时一直用它。
 */
@Slf4j
@Service
public class ModelCatalogService {

    private static final String CATALOG_URL = "https://models.dev/api.json";
    private static final int TIMEOUT_MS = 15_000;
    private static final long TTL_MILLIS = TimeUnit.HOURS.toMillis(24);
    private static final String FALLBACK_RESOURCE = "model-catalog/fallback.json";
    /** 后缀匹配时，较短一侧至少要有这么多字符，避免命中过短的公共片段。 */
    private static final int MIN_SUFFIX_LENGTH = 4;

    private final ScheduledExecutorService refresher = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "model-catalog-refresh");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean refreshing = new AtomicBoolean(false);

    /** 当前生效的能力目录快照，初始为内置兜底目录。 */
    private volatile Map<String, ModelCapability> catalog = Map.of();

    /** 下一次允许刷新远端目录的时间戳（毫秒）。 */
    private volatile long nextRefreshAt = 0L;

    @PostConstruct
    void init() {
        catalog = parse(loadFallbackJson());
        log.info("[ModelCatalog] 已加载内置兜底目录，模型数={}", catalog.size());
        triggerRefreshIfDue();
    }

    @PreDestroy
    void shutdown() {
        refresher.shutdownNow();
    }

    /**
     * 按模型标识查能力。查不到返回空，调用方保持原值即可。
     *
     * <p>匹配顺序：完全相等 → 去掉 {@code provider/} 前缀 → 忽略大小写 → 后缀匹配。
     */
    public Optional<ModelCapability> lookup(String modelId) {
        triggerRefreshIfDue();
        return lookupIn(catalog, modelId);
    }

    private Optional<ModelCapability> lookupIn(Map<String, ModelCapability> snapshot, String modelId) {
        if (StrUtil.isBlank(modelId) || snapshot.isEmpty()) {
            return Optional.empty();
        }
        String id = modelId.trim();

        ModelCapability exact = snapshot.get(id);
        if (exact != null) {
            return Optional.of(exact);
        }

        int slash = id.indexOf('/');
        if (slash > 0 && slash < id.length() - 1) {
            ModelCapability stripped = snapshot.get(id.substring(slash + 1));
            if (stripped != null) {
                return Optional.of(stripped);
            }
        }

        String lower = id.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, ModelCapability> entry : snapshot.entrySet()) {
            if (entry.getKey().toLowerCase(Locale.ROOT).equals(lower)) {
                return Optional.of(entry.getValue());
            }
        }

        for (Map.Entry<String, ModelCapability> entry : snapshot.entrySet()) {
            String key = entry.getKey().toLowerCase(Locale.ROOT);
            String shorter = key.length() <= lower.length() ? key : lower;
            String longer = key.length() <= lower.length() ? lower : key;
            if (shorter.length() >= MIN_SUFFIX_LENGTH && longer.endsWith(shorter)) {
                return Optional.of(entry.getValue());
            }
        }
        return Optional.empty();
    }

    private void triggerRefreshIfDue() {
        long now = System.currentTimeMillis();
        if (now < nextRefreshAt) {
            return;
        }
        if (!refreshing.compareAndSet(false, true)) {
            return;
        }
        // 无论成功失败，TTL 内不再重试，避免拉取模型时反复打网络。
        nextRefreshAt = now + TTL_MILLIS;
        refresher.execute(this::refresh);
    }

    private void refresh() {
        try {
            String json = HttpUtil.get(CATALOG_URL, TIMEOUT_MS);
            Map<String, ModelCapability> parsed = parse(json);
            if (parsed.isEmpty()) {
                log.warn("[ModelCatalog] models.dev 返回空目录，继续使用现有快照");
                return;
            }
            catalog = parsed;
            log.info("[ModelCatalog] 已刷新 models.dev 目录，模型数={}", parsed.size());
        } catch (Exception failure) {
            log.warn("[ModelCatalog] 拉取 models.dev 失败，继续使用现有目录: {}", failure.toString());
        } finally {
            refreshing.set(false);
        }
    }

    private String loadFallbackJson() {
        try {
            ClassPathResource resource = new ClassPathResource(FALLBACK_RESOURCE);
            if (!resource.exists()) {
                log.warn("[ModelCatalog] 未找到兜底目录: {}", FALLBACK_RESOURCE);
                return null;
            }
            return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception failure) {
            log.warn("[ModelCatalog] 加载兜底目录失败: {}", failure.toString());
            return null;
        }
    }

    /** 解析 models.dev / fallback 同构的 {@code {provider: {models: {id: {...}}}}} 结构。 */
    private Map<String, ModelCapability> parse(String json) {
        Map<String, ModelCapability> result = new LinkedHashMap<>();
        if (StrUtil.isBlank(json)) {
            return result;
        }
        try {
            JSONObject root = JSONUtil.parseObj(json);
            for (String provider : root.keySet()) {
                JSONObject providerObject = root.getJSONObject(provider);
                if (providerObject == null) {
                    continue;
                }
                JSONObject models = providerObject.getJSONObject("models");
                if (models == null) {
                    continue;
                }
                for (String modelId : models.keySet()) {
                    JSONObject model = models.getJSONObject(modelId);
                    if (model == null) {
                        continue;
                    }
                    ModelCapability capability = toCapability(model);
                    result.putIfAbsent(modelId, capability);
                    String canonicalId = model.getStr("id");
                    if (StrUtil.isNotBlank(canonicalId)) {
                        result.putIfAbsent(canonicalId, capability);
                    }
                }
            }
        } catch (Exception failure) {
            log.warn("[ModelCatalog] 解析能力目录失败: {}", failure.toString());
        }
        return result;
    }

    private ModelCapability toCapability(JSONObject model) {
        List<String> inputModalities = List.of();
        JSONObject modalities = model.getJSONObject("modalities");
        if (modalities != null) {
            JSONArray input = modalities.getJSONArray("input");
            if (input != null) {
                inputModalities = List.copyOf(input.toList(String.class));
            }
        }

        Integer contextWindow = null;
        JSONObject limit = model.getJSONObject("limit");
        if (limit != null) {
            contextWindow = limit.getInt("context");
        }

        boolean supportReasoning = Boolean.TRUE.equals(model.getBool("reasoning"));

        List<String> reasoningEfforts = new ArrayList<>();
        JSONArray reasoningOptions = model.getJSONArray("reasoning_options");
        if (reasoningOptions != null) {
            for (int index = 0; index < reasoningOptions.size(); index++) {
                JSONObject option = reasoningOptions.getJSONObject(index);
                if (option == null) {
                    continue;
                }
                JSONArray values = option.getJSONArray("values");
                if (values == null) {
                    continue;
                }
                for (String value : values.toList(String.class)) {
                    if (StrUtil.isNotBlank(value)) {
                        reasoningEfforts.add(value);
                    }
                }
            }
        }

        return new ModelCapability(
                inputModalities,
                contextWindow,
                supportReasoning,
                List.copyOf(reasoningEfforts),
                model.getStr("name"));
    }
}
