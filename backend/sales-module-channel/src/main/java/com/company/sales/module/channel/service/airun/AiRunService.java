package com.company.sales.module.channel.service.airun;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.airun.vo.*;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * AI业务运行与人工采纳 Service 接口
 *
 * @author 渠道经营平台
 */
public interface AiRunService {

    /**
     * 获得AI业务运行与人工采纳
     *
     * @param id 编号
     * @return AI业务运行与人工采纳
     */
    AiRunDO getAiRun(Long id);

    /**
     * 获得AI业务运行与人工采纳分页
     *
     * @param pageReqVO 分页查询
     * @return AI业务运行与人工采纳分页
     */
    PageResult<AiRunDO> getAiRunPage(AiRunPageReqVO pageReqVO);

    /**
     * 调用概览：今日调用次数 / 今日 token / 今日失败 / 近 7 天日均 token / 处于熔断的模型
     * （数字全部来自真实模型调用流水 channel_ai_call_log，不是业务结果表）
     */
    AiRunSummaryRespVO summary();

    /**
     * 模型调用流水分页（channel_ai_call_log，每次调用都记，不管成败）
     *
     * @param pageReqVO 分页查询
     * @return 模型调用流水分页
     */
    PageResult<AiCallLogRespVO> getCallLogPage(AiCallLogPageReqVO pageReqVO);

}
