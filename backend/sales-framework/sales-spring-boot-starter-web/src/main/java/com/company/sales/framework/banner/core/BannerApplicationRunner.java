package com.company.sales.framework.banner.core;

import cn.hutool.core.thread.ThreadUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.util.ClassUtils;

import java.util.concurrent.TimeUnit;

/**
 * 项目启动成功后，提供文档相关的地址
 *
 * @author 渠道商机管理平台
 */
@Slf4j
public class BannerApplicationRunner implements ApplicationRunner {

    @Override
    public void run(ApplicationArguments args) {
        ThreadUtil.execute(() -> {
            ThreadUtil.sleep(1, TimeUnit.SECONDS); // 延迟 1 秒，保证输出到结尾
            log.info("\n----------------------------------------------------------\n\t" +
                            "项目启动成功！\n\t" +
                            "接口文档: \t{} \n\t" +
                            "开发文档: \t{} \n\t" +
                            "视频教程: \t{} \n" +
                            "----------------------------------------------------------",
                    "https://doc.channel-sales.cn/api-doc/",
                    "https://doc.channel-sales.cn",
                    "https://t.zsxq.com/02Yf6M7Qn");

            // 工作流
            if (isNotPresent("com.company.sales.module.bpm.framework.flowable.config.BpmFlowableConfiguration")) {
                System.out.println("[工作流模块 sales-module-bpm - 已禁用][参考 https://doc.channel-sales.cn/bpm/ 开启]");
            }
// AI 大模型
            if (isNotPresent("com.company.sales.module.ai.framework.web.config.AiWebConfiguration")) {
                System.out.println("[AI 大模型 sales-module-ai - 已禁用][参考 https://doc.channel-sales.cn/ai/build/ 开启]");
            }
        });
    }

    private static boolean isNotPresent(String className) {
        return !ClassUtils.isPresent(className, ClassUtils.getDefaultClassLoader());
    }

}
