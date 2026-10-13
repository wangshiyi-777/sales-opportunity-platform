package com.company.sales.module.channel.service.aitoolcall;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.aitoolcall.vo.*;
import com.company.sales.module.channel.dal.dataobject.aitoolcall.AiToolCallDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * AI受限工具调用及确认留痕 Service 接口
 *
 * @author 渠道经营平台
 */
public interface AiToolCallService {

    /**
     * 获得AI受限工具调用及确认留痕
     *
     * @param id 编号
     * @return AI受限工具调用及确认留痕
     */
    AiToolCallDO getAiToolCall(Long id);

    /**
     * 获得AI受限工具调用及确认留痕分页
     *
     * @param pageReqVO 分页查询
     * @return AI受限工具调用及确认留痕分页
     */
    PageResult<AiToolCallDO> getAiToolCallPage(AiToolCallPageReqVO pageReqVO);

}
