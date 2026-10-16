package com.company.sales.module.channel.controller.admin.handover;

import cn.idev.excel.ExcelWriter;
import cn.idev.excel.FastExcelFactory;
import cn.idev.excel.converters.longconverter.LongStringConverter;
import cn.idev.excel.write.metadata.WriteSheet;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.http.HttpUtils;
import com.company.sales.framework.excel.core.handler.ColumnWidthMatchStyleStrategy;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverContactVO;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverDebtVO;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverPackageRespVO;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverPromiseVO;
import com.company.sales.module.channel.controller.admin.handover.vo.HandoverStatusVO;
import com.company.sales.module.channel.service.handover.ChannelHandoverService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 一键交接包")
@RestController
@RequestMapping("/channel/handover")
@Validated
public class ChannelHandoverController {

    @Resource
    private ChannelHandoverService handoverService;

    @GetMapping("/package")
    @Operation(summary = "获得交接包：现状、欠款、未兑现承诺、对接人、近期催款日志")
    @Parameter(name = "channelPartyId", description = "渠道主体编号，为空导出全部渠道", example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:handover:query')")
    public CommonResult<HandoverPackageRespVO> handover(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(handoverService.handover(channelPartyId));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出交接包 Excel（现状、欠款、承诺、对接人 四个 Sheet）")
    @Parameter(name = "channelPartyId", description = "渠道主体编号，为空导出全部渠道", example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:handover:export')")
    public void exportHandoverExcel(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId,
                                    HttpServletResponse response) throws IOException {
        HandoverPackageRespVO pack = handoverService.handoverForExport(channelPartyId);
        ExcelWriter writer = FastExcelFactory.write(response.getOutputStream())
                .autoCloseStream(false)
                .registerWriteHandler(new ColumnWidthMatchStyleStrategy())
                .registerConverter(new LongStringConverter())
                .build();
        WriteSheet statusSheet = FastExcelFactory.writerSheet(0, "现状").head(HandoverStatusVO.class).build();
        writer.write(List.of(pack.getStatus()), statusSheet);
        WriteSheet debtSheet = FastExcelFactory.writerSheet(1, "欠款").head(HandoverDebtVO.class).build();
        writer.write(pack.getDebts(), debtSheet);
        WriteSheet promiseSheet = FastExcelFactory.writerSheet(2, "承诺").head(HandoverPromiseVO.class).build();
        writer.write(pack.getPromises(), promiseSheet);
        WriteSheet contactSheet = FastExcelFactory.writerSheet(3, "对接人").head(HandoverContactVO.class).build();
        writer.write(pack.getContacts(), contactSheet);
        writer.finish();
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8("交接包.xls"));
        response.setContentType("application/vnd.ms-excel;charset=UTF-8");
    }
}
