package com.company.sales.module.channel.util;

import com.company.sales.framework.common.exception.ServiceException;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * P2-13：全量导出统一上限工具。
 *
 * <p>所有「查全部再写 Excel」的导出都先把 pageSize 设成 {@link #cap()}（= 上限 + 1），
 * 拿回列表后用 {@link #assertWithinLimit} 检查：超过上限就抛业务错误提示缩小筛选，
 * 不再一次性把几十万行拉进内存（并可能拖垮 JVM）。
 *
 * <p>用法：
 * <pre>
 *   pageReqVO.setPageSize(ChannelExportLimiter.cap());
 *   List&lt;X&gt; list = service.getPage(pageReqVO).getList();
 *   ChannelExportLimiter.assertWithinLimit(list, "渠道 / 类型 / 时间");
 * </pre>
 */
public final class ChannelExportLimiter {

    /** 单次导出最大行数 */
    public static final int MAX_ROWS = 50_000;

    private ChannelExportLimiter() {
    }

    /** 传给 pageSize 的「上限 + 1」：拿回来恰好超过上限就能判断「超额」。 */
    public static int cap() {
        return MAX_ROWS + 1;
    }

    /** 超过上限抛业务错误，提示按给定维度缩小筛选。 */
    public static void assertWithinLimit(java.util.List<?> rows, String hint) {
        if (rows != null && rows.size() > MAX_ROWS) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(),
                    "符合条件的数据超过 " + MAX_ROWS + " 行，请缩小筛选范围（按" + hint + "）后再导出");
        }
    }
}
