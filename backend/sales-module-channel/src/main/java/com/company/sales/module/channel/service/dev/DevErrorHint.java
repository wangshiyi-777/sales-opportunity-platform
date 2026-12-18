package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;

/**
 * 错误 → 中文原因 + 怎么办（研发日志 1.4）。
 * 日志写三样：原因（一句中文）、怎么办（一句）、原始错误（前端默认折叠）。
 */
public final class DevErrorHint {

    private DevErrorHint() {
    }

    /** 识别结果：原因 + 怎么办 */
    public record Hint(String reason, String hint) {
    }

    public static Hint of(String error) {
        String value = StrUtil.blankToDefault(error, "");
        String upper = value.toUpperCase();
        if (upper.contains("401") && (upper.contains("CODEUP") || upper.contains("TOKEN") || value.contains("令牌"))) {
            return new Hint("令牌失效或过期", "去研发设置更换令牌");
        }
        if (value.contains("令牌") && value.contains("过期")) {
            return new Hint("令牌失效或过期", "去研发设置更换令牌");
        }
        if (upper.contains("403")) {
            return new Hint("令牌对这个仓库没有读权限", "在 Codeup 里把令牌账号加进仓库，或换令牌");
        }
        if (upper.contains("404")) {
            return new Hint("仓库已删除或改名", "下次同步目录后会标记已删除，不用处理");
        }
        // P1-B：线上排查发现 `Cannot run program "git" (in directory "...")` 的真实原因是
        // `posix_spawn failed, error: 11 (Resource temporarily unavailable)`——也就是进程/线程数触顶，
        // 不是没装 git，也不一定是目录没了。先识别这一种，避免误报。
        if (upper.contains("POSIX_SPAWN") || value.contains("Resource temporarily unavailable")
                || upper.contains("TOO MANY OPEN FILES") || value.contains("EAGAIN")) {
            return new Hint("服务器进程/资源紧张，git 起不来", "稍后自动重试；长时间不停就重启后端服务或调高进程上限");
        }
        // 代码副本目录确实不在了（被清理）：只认我们自己在 git()/gitCatFileBatch() 抛的那句，
        // 不再用模糊的 No such file or directory（会误吞其它文件缺失）。
        if (value.contains("代码副本目录不存在（可能已被清理）")) {
            return new Hint("代码副本不在了（可能被清理）", "点这个仓库「重新克隆」，下次分析会自动重建副本");
        }
        // 目录在、但 start() 抛了我们固定的「服务器找不到 git 程序」——这才是真没装 git
        if (value.contains("服务器找不到 git 程序")) {
            return new Hint("服务器没装 git，无法拉取代码副本", "运维在运行镜像里装 git 后重新同步；装好后无需改配置");
        }
        // 只剩 go 自身找不到可执行文件的情形：明确 command not found 才提示没装 git
        if (value.contains("git: command not found") || upper.contains("GIT: COMMAND NOT FOUND")
                || value.contains("找不到 git") || value.contains("git 命令不存在")) {
            return new Hint("服务器没装 git，无法拉取代码副本", "运维在运行镜像里装 git 后重新同步；装好后无需改配置");
        }
        // 其它 `Cannot run program "git"`（in directory 但原因不明）：按副本/资源问题兜底提示，且不再直出原始文本
        if (value.contains("Cannot run program \"git\"") || value.contains("Cannot run program 'git'")) {
            return new Hint("git 起不来或代码副本异常", "先重试；一直失败就点「重新克隆」，仍不行看技术详情发给管理员");
        }
        // HttpClient 已关闭：非阻塞客户端超时 / 连接池关闭，通常重试即可（放在通用超时之前，避免误判成 Codeup 网络不通）
        if ((upper.contains("HTTPCLIENT") && (upper.contains("CLOSED") || value.contains("已关闭")))
                || value.contains("Connection pool shut down")) {
            return new Hint("后台网络连接已关闭", "下一轮会自动重试；连续失败就重启服务");
        }
        // JDBC / SQL 原始异常：只认明确的驱动/SQL 异常类名，不要 contains("SQL")（会误吞普通说明文字）
        if (upper.contains("SQLEXCEPTION") || upper.contains("SQLSYNTAX") || upper.contains("JDBC")
                || upper.contains("BADSQLGRAMMAR") || value.contains("Deadlock") || value.contains("Lock wait")) {
            return new Hint("数据库读写失败或等待超时", "稍后自动重试；连续失败请联系管理员查库");
        }
        if (value.contains("超时") || value.contains("Timeout") || value.contains("timed out")
                || value.contains("Connection") || value.contains("连接")) {
            return new Hint("Codeup 响应慢或网络不通", "下一轮会自动重试；连续失败就检查服务器网络");
        }
        if (value.contains("合法 JSON") || value.contains("解析")) {
            return new Hint("模型输出格式不对（已重试）", "点重新分析；连续失败就检查 AI 模型配置");
        }
        if (value.contains("余额不足") || value.contains("402") || value.contains("Insufficient")) {
            return new Hint("模型余额不足", "去模型平台充值，充值后到「AI 设置」点「恢复」");
        }
        if (value.contains("熔断") || value.contains("已暂停")) {
            return new Hint("已熔断，本次未调用", "先处理上面那条原因，再到「AI 设置」点「恢复」");
        }
        if (value.contains("密钥失效") || value.contains("Invalid API key")) {
            return new Hint("模型密钥失效", "到「AI 设置」更换密钥");
        }
        if (value.contains("限流") || value.contains("429")) {
            return new Hint("模型限流", "会自动放慢，不用处理");
        }
        if (value.contains("额度")) {
            return new Hint("今日 AI 额度已用完", "明天自动继续，或在研发设置里调高上限");
        }
        if (value.contains("模型") && (value.contains("失败") || value.contains("不可用"))) {
            return new Hint("模型服务不可用或密钥失效", "检查 AI 模型配置");
        }
        if (value.contains("认证") || value.contains("authentication") || value.contains("could not read")) {
            return new Hint("令牌不能用来克隆", "检查令牌权限，或在研发设置里配克隆账号");
        }
        if (value.contains("磁盘") || value.contains("No space")) {
            return new Hint("服务器磁盘空间不足", "清理磁盘或在研发设置里调低副本上限");
        }
        if (value.contains("已达上限") || value.contains("尝试次数")) {
            return new Hint("自动分析已失败 2 次，不再自动重试", "打开仓库手动点「重新分析」");
        }
        if (value.contains("过大")) {
            return new Hint("仓库过大", "这个仓库只走接口方式，不保留本地副本");
        }
        return new Hint("未知错误", "把原始错误发给管理员");
    }
}
