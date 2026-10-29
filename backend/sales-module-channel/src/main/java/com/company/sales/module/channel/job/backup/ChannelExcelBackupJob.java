package com.company.sales.module.channel.job.backup;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.backup.ChannelExcelBackupService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 每周日凌晨导出全量 Excel：项目 / 合同 / 应收 / 到账 / 开票 / 渠道欠款与还款。
 *
 * <p>系统做主账本以后，这是数据库每天备份之外的第二道保险——就算系统打不开，
 * 手上也有一份能看的账。服务器只保留最近 8 份。
 */
@Slf4j
@Component
public class ChannelExcelBackupJob implements JobHandler {

    @Resource
    private ChannelExcelBackupService backupService;

    @Override
    @TenantJob
    public String execute(String param) {
        String fileName = backupService.export();
        log.info("[execute][渠道全量 Excel 备份完成：{}]", fileName);
        return "已导出 " + fileName;
    }
}
