package com.company.sales.module.channel.service.importexcel;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Excel 导入的纯逻辑规则（不连库）。
 */
class ChannelExcelImportLabelsTest {

    /**
     * 标签表必须容忍 null key：库里结算方式、阶段这些字段老数据常为空。
     * 以前用 Map.of(...) 建的不可变 Map 对 null key 调 get / getOrDefault 会直接抛
     * NullPointerException，导致整行导入失败（线上曾出现 6 行失败）。
     */
    @Test
    void labelMapsTolerateNullKeys() {
        for (var labelMap : List.of(
                ChannelExcelImportService.SETTLEMENT_LABEL,
                ChannelExcelImportService.STAGE_LABEL,
                ChannelExcelImportService.PROJECT_STATUS_LABEL)) {
            assertEquals("空", labelMap.getOrDefault(null, "空"));
            assertNull(labelMap.get(null));
        }
        assertEquals("云公司", ChannelExcelImportService.SETTLEMENT_LABEL.get("cloud"));
        assertEquals("赢单", ChannelExcelImportService.STAGE_LABEL.get("won"));
        assertEquals("交付中", ChannelExcelImportService.PROJECT_STATUS_LABEL.get("delivering"));
    }
}
