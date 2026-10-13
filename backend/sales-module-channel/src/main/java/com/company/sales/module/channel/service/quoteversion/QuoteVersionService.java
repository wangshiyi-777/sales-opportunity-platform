package com.company.sales.module.channel.service.quoteversion;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.quoteversion.vo.*;
import com.company.sales.module.channel.dal.dataobject.quoteversion.QuoteVersionDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 分层报价版本 Service 接口
 *
 * @author 渠道经营平台
 */
public interface QuoteVersionService {

    /**
     * 获得分层报价版本
     *
     * @param id 编号
     * @return 分层报价版本
     */
    QuoteVersionDO getQuoteVersion(Long id);

    /**
     * 获得分层报价版本分页
     *
     * @param pageReqVO 分页查询
     * @return 分层报价版本分页
     */
    PageResult<QuoteVersionDO> getQuoteVersionPage(QuoteVersionPageReqVO pageReqVO);

}
