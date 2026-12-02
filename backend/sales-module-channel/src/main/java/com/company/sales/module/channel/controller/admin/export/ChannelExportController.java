package com.company.sales.module.channel.controller.admin.export;

import com.company.sales.framework.excel.core.util.ExcelUtils;
import com.company.sales.module.channel.controller.admin.export.vo.DebtExportRowVO;
import com.company.sales.module.channel.service.export.ChannelExportService;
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

@Tag(name = "管理后台 - 导出中心")
@RestController
@RequestMapping("/channel/export")
@Validated
public class ChannelExportController {

    @Resource
    private ChannelExportService exportService;

    @GetMapping("/debt-excel")
    @Operation(summary = "导出欠款/项目清单 Excel")
    @Parameter(name = "channelPartyId", description = "渠道主体编号，为空导出全部", example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:export:debt') && @ss.hasPermission('channel:debt:query') && @ss.hasPermission('channel:finance:secret')")
    public void exportDebtExcel(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId,
                                HttpServletResponse response) throws IOException {
        List<DebtExportRowVO> rows = exportService.debtRows(channelPartyId);
        ExcelUtils.write(response, "欠款项目清单.xls", "数据", DebtExportRowVO.class, rows);
    }
}
