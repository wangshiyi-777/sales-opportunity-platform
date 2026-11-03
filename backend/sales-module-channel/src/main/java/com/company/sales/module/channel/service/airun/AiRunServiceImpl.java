package com.company.sales.module.channel.service.airun;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import com.company.sales.module.channel.controller.admin.airun.vo.*;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.airun.AiRunMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * AI业务运行与人工采纳 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class AiRunServiceImpl implements AiRunService {

    @Resource
    private AiRunMapper aiRunMapper;
    /** AI 调用守卫（agent 模块 bean）：调用流水与熔断状态的唯一真实来源 */
    @Resource
    private AfvAiGuard aiGuard;

    @Override
    public AiRunDO getAiRun(Long id) {
        return aiRunMapper.selectById(id);
    }

    @Override
    public PageResult<AiRunDO> getAiRunPage(AiRunPageReqVO pageReqVO) {
        return aiRunMapper.selectPage(pageReqVO);
    }

    @Override
    public AiRunSummaryRespVO summary() {
        // 数字全部来自真实模型调用流水 channel_ai_call_log（含熔断状态），不再用业务结果表 channel_ai_run
        Map<String, Object> data = aiGuard.summary();
        AiRunSummaryRespVO vo = new AiRunSummaryRespVO();
        vo.setTodayCount(toLong(data.get("todayCalls")));
        vo.setTodayFailed(toLong(data.get("todayFailed")));
        vo.setTodayTokens(toLong(data.get("todayTokens")));
        vo.setWeekAvgTokens(toLong(data.get("weekAvgTokens")));
        vo.setBreakers(toBreakers(data.get("breakers")));
        return vo;
    }

    @Override
    public PageResult<AiCallLogRespVO> getCallLogPage(AiCallLogPageReqVO pageReqVO) {
        Map<String, Object> data = aiGuard.page(pageReqVO.getCaller(), pageReqVO.getStatus(),
                pageReqVO.getStartTime(), pageReqVO.getEndTime(),
                pageReqVO.getPageNo(), pageReqVO.getPageSize());
        List<AiCallLogRespVO> list = new ArrayList<>();
        Object rows = data.get("list");
        if (rows instanceof List<?> rowList) {
            for (Object row : rowList) {
                if (row instanceof Map<?, ?> map) {
                    list.add(toCallLog(map));
                }
            }
        }
        Long total = toLong(data.get("total"));
        return new PageResult<>(list, total == null ? 0L : total);
    }

    /** channel_ai_breaker 行 → 熔断模型 VO */
    private List<AiCallBreakerVO> toBreakers(Object raw) {
        List<AiCallBreakerVO> breakers = new ArrayList<>();
        if (!(raw instanceof List<?> list)) {
            return breakers;
        }
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            AiCallBreakerVO vo = new AiCallBreakerVO();
            vo.setModelId(toLong(map.get("model_id")));
            vo.setModelName(toStr(map.get("model_name")));
            vo.setState(toStr(map.get("state")));
            vo.setFailKind(toStr(map.get("fail_kind")));
            vo.setReason(toStr(map.get("reason")));
            vo.setStartedTime(toTime(map.get("started_time")));
            breakers.add(vo);
        }
        return breakers;
    }

    /** channel_ai_call_log 行（JdbcTemplate 返回的 snake_case Map）→ 调用流水 VO */
    private AiCallLogRespVO toCallLog(Map<?, ?> map) {
        AiCallLogRespVO vo = new AiCallLogRespVO();
        vo.setId(toLong(map.get("id")));
        vo.setCaller(toStr(map.get("caller")));
        vo.setRefType(toStr(map.get("ref_type")));
        vo.setRefId(toLong(map.get("ref_id")));
        vo.setRefName(toStr(map.get("ref_name")));
        vo.setModelId(toLong(map.get("model_id")));
        vo.setModelName(toStr(map.get("model_name")));
        vo.setStatus(toStr(map.get("status")));
        vo.setFailKind(toStr(map.get("fail_kind")));
        vo.setHttpStatus(toInt(map.get("http_status")));
        vo.setErrorMessage(toStr(map.get("error_message")));
        vo.setAttempt(toInt(map.get("attempt")));
        vo.setInputTokens(toInt(map.get("input_tokens")));
        vo.setOutputTokens(toInt(map.get("output_tokens")));
        vo.setTokensEstimated(toBool(map.get("tokens_estimated")));
        vo.setDurationMs(toLong(map.get("duration_ms")));
        vo.setStartedTime(toTime(map.get("started_time")));
        vo.setCreateTime(toTime(map.get("create_time")));
        return vo;
    }

    private static Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(String.valueOf(value));
    }

    private static Integer toInt(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.valueOf(String.valueOf(value));
    }

    private static Boolean toBool(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        if (value instanceof byte[] bytes) {
            return bytes.length > 0 && bytes[0] != 0;
        }
        return Boolean.valueOf(String.valueOf(value));
    }

    private static String toStr(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static LocalDateTime toTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime time) {
            return time;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.util.Date date) {
            return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
        }
        return null;
    }

}
