package com.company.sales.module.agent.service.ai.run.model;

import lombok.Data;

/**
 * 一次运行累计的 token 用量。
 *
 * <p>给「按运行累加用量、超上限就不再发下一个模块」这类门控用。
 * {@code unknownCount} 是供应商没回用量、被标记为未知的调用数——
 * 它大于 0 时，累加值偏小，门控要按「可能还有未计入的消耗」处理，别当成精确值。
 */
@Data
public class AgentRunTokenUsage {

    private Long inputTokens = 0L;
    private Long outputTokens = 0L;
    private Long cacheTokens = 0L;
    /** 该运行记录在案的模型调用次数 */
    private Long callCount = 0L;
    /** 供应商没回用量、被标记为未知的调用次数 */
    private Long unknownCount = 0L;

    /** 输入 + 输出（缓存不计入总量，单独看） */
    public long totalTokens() {
        return value(inputTokens) + value(outputTokens);
    }

    /** 有没有「未知用量」的调用——有的话这个累加值不完整 */
    public boolean hasUnknownUsage() {
        return value(unknownCount) > 0L;
    }

    private static long value(Long number) {
        return number == null ? 0L : number;
    }
}
