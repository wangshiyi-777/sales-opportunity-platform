package com.company.sales.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 项目的启动类
 *
 * 如果你碰到启动的问题，请认真阅读 https://doc.channel-sales.cn/quick-start/ 文章
 * 如果你碰到启动的问题，请认真阅读 https://doc.channel-sales.cn/quick-start/ 文章
 * 如果你碰到启动的问题，请认真阅读 https://doc.channel-sales.cn/quick-start/ 文章
 *
 * @author 渠道商机管理平台
 */
@SuppressWarnings("SpringComponentScan") // 忽略 IDEA 无法识别 ${sales.info.base-package}
@SpringBootApplication(scanBasePackages = {"${sales.info.base-package}.server", "${sales.info.base-package}.module"})
public class SalesServerApplication {

    public static void main(String[] args) {
        // 如果你碰到启动的问题，请认真阅读 https://doc.channel-sales.cn/quick-start/ 文章
        // 如果你碰到启动的问题，请认真阅读 https://doc.channel-sales.cn/quick-start/ 文章
        // 如果你碰到启动的问题，请认真阅读 https://doc.channel-sales.cn/quick-start/ 文章

        SpringApplication.run(SalesServerApplication.class, args);
//        new SpringApplicationBuilder(SalesServerApplication.class)
//                .applicationStartup(new BufferingApplicationStartup(20480))
//                .run(args);

        // 如果你碰到启动的问题，请认真阅读 https://doc.channel-sales.cn/quick-start/ 文章
        // 如果你碰到启动的问题，请认真阅读 https://doc.channel-sales.cn/quick-start/ 文章
        // 如果你碰到启动的问题，请认真阅读 https://doc.channel-sales.cn/quick-start/ 文章
    }

}
