package com.company.sales.module.channel.service.airun;

import cn.hutool.core.collection.CollUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.airun.vo.*;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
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
    @Resource
    private JdbcTemplate jdbcTemplate;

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
        Long tenant = ChannelTenantContext.tenantId();
        AiRunSummaryRespVO vo = new AiRunSummaryRespVO();
        vo.setTodayCount(longValue("SELECT COUNT(*) FROM channel_ai_run WHERE tenant_id=? AND deleted=0"
                + " AND create_time>=CURDATE() AND create_time<CURDATE()+INTERVAL 1 DAY", tenant));
        vo.setTodayTokens(longValue("SELECT COALESCE(SUM(input_tokens+output_tokens),0) FROM channel_ai_run"
                + " WHERE tenant_id=? AND deleted=0 AND create_time>=CURDATE() AND create_time<CURDATE()+INTERVAL 1 DAY", tenant));
        vo.setTodayFailed(longValue("SELECT COUNT(*) FROM channel_ai_run WHERE tenant_id=? AND deleted=0 AND status='failed'"
                + " AND create_time>=CURDATE() AND create_time<CURDATE()+INTERVAL 1 DAY", tenant));
        vo.setWeekAvgTokens(longValue("SELECT COALESCE(ROUND(SUM(input_tokens+output_tokens)/7),0) FROM channel_ai_run"
                + " WHERE tenant_id=? AND deleted=0 AND create_time>=CURDATE()-INTERVAL 6 DAY AND create_time<CURDATE()+INTERVAL 1 DAY", tenant));
        return vo;
    }

    private Long longValue(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

}
