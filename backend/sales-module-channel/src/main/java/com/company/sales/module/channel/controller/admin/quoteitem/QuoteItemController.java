package com.company.sales.module.channel.controller.admin.quoteitem;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.constraints.*;
import jakarta.validation.*;
import jakarta.servlet.http.*;
import java.util.*;
import java.io.IOException;

import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import static com.company.sales.framework.common.pojo.CommonResult.success;

import com.company.sales.framework.excel.core.util.ExcelUtils;

import com.company.sales.framework.apilog.core.annotation.ApiAccessLog;
import static com.company.sales.framework.apilog.core.enums.OperateTypeEnum.*;

import com.company.sales.module.channel.controller.admin.quoteitem.vo.*;
import com.company.sales.module.channel.dal.dataobject.quoteitem.QuoteItemDO;
import com.company.sales.module.channel.service.quoteitem.QuoteItemService;

@Tag(name = "管理后台 - 分层报价明细快照")
@RestController
@RequestMapping("/channel/quote-item")
@Validated
public class QuoteItemController {

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    @Resource
    private QuoteItemService quoteItemService;

    @GetMapping("/get")
    @Operation(summary = "获得分层报价明细快照")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:quote-item:query')")
    public CommonResult<QuoteItemRespVO> getQuoteItem(@RequestParam("id") Long id) {
        QuoteItemDO quoteItem = quoteItemService.getQuoteItem(id);
        return success(priceMasker.mask(BeanUtils.toBean(quoteItem, QuoteItemRespVO.class)));
    }

    @GetMapping("/page")
    @Operation(summary = "获得分层报价明细快照分页")
    @PreAuthorize("@ss.hasPermission('channel:quote-item:query')")
    public CommonResult<PageResult<QuoteItemRespVO>> getQuoteItemPage(@Valid QuoteItemPageReqVO pageReqVO) {
        PageResult<QuoteItemDO> pageResult = quoteItemService.getQuoteItemPage(pageReqVO);
        PageResult<QuoteItemRespVO> result = BeanUtils.toBean(pageResult, QuoteItemRespVO.class);
        result.getList().forEach(priceMasker::mask);
        return success(result);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出分层报价明细快照 Excel")
    @PreAuthorize("@ss.hasPermission('channel:quote-item:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportQuoteItemExcel(@Valid QuoteItemPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<QuoteItemDO> list = quoteItemService.getQuoteItemPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "分层报价明细快照.xls", "数据", QuoteItemRespVO.class,
                        BeanUtils.toBean(list, QuoteItemRespVO.class).stream().map(priceMasker::mask).toList());
    }

}
