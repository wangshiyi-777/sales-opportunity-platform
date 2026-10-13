package com.company.sales.module.channel.service.quoteitem;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.quoteitem.vo.*;
import com.company.sales.module.channel.dal.dataobject.quoteitem.QuoteItemDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 分层报价明细快照 Service 接口
 *
 * @author 渠道经营平台
 */
public interface QuoteItemService {

    /**
     * 获得分层报价明细快照
     *
     * @param id 编号
     * @return 分层报价明细快照
     */
    QuoteItemDO getQuoteItem(Long id);

    /**
     * 获得分层报价明细快照分页
     *
     * @param pageReqVO 分页查询
     * @return 分层报价明细快照分页
     */
    PageResult<QuoteItemDO> getQuoteItemPage(QuoteItemPageReqVO pageReqVO);

}
