package com.company.sales.module.channel.service.inbox;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 全局「随手丢」收件箱（二期 §2.1）。
 *
 * <p>只负责「收下来 → AI 认领项目并拆成候选卡片 → 存起来」。真正落库由
 * {@code ChannelInboxAdoptService} 调各业务的正式服务完成，这里绝不直接写业务表，
 * 保证「没点确认就不污染账本」。
 *
 * <p>AI 不可用时降级：认领不到商机（置空），整段原文作为一条「记一笔」跟进候选，
 * 由人手动选项目后确认——不阻断投递。
 */
@Service
public class ChannelInboxService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ChannelInboxService.class);

    /** 拆单智能体类型：必须与 ChannelAgentLlmClient.KNOWN_AGENTS 和 AiAgentRegistry 白名单同步 */
    public static final String AGENT_INBOX_PARSE = "inbox_parse";

    @Resource
    private JdbcTemplate jdbcTemplate;
    /** 四期：AI 拆解在事务外，只有落库那一步用短事务（单测环境没有该 bean，取不到就直接执行） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.transaction.support.TransactionTemplate transactionTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    /** 四期：列表按本单关系脱敏财务卡片金额 */
    @Resource
    private com.company.sales.module.channel.service.permission.ChannelAccessContext accessContext;
    @Resource
    private ChannelAgentLlmClient llmClient;
    /** 看图识别与文件服务：单测环境可能没有，可选注入（拿不到就跳过附件解析） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.company.sales.module.channel.service.ai.ChannelVisionRecognizer visionRecognizer;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.company.sales.module.infra.service.file.FileService fileService;

    /** 投递一条（文本 + 可选附件），立即返回拆解结果供前端展示确认 */
    public Map<String, Object> submit(SubmitRequest request) {
        businessGuard.requirePermission("channel:inbox:create");
        return save(request, businessGuard.actor());
    }

    /**
     * 机器人入站用：没有登录态，以配置的系统账号身份写入（权限已由 Webhook 验签把关）。
     */
    public Map<String, Object> submitAsUser(SubmitRequest request, Long userId) {
        return save(request, userId);
    }

    /**
     * 机器人入站（R6-07）：先插入占位（依赖 uk_inbox_external_msg 唯一键原子去重），再解析补全。
     *
     * <p>原来 Webhook 是「先查重、再解析、再插入」：两条相同消息并发进来会都先跑完 AI 解析，最后由
     * 唯一键撞键报 500，平台以为失败反复重投。现在改成先抢占：以 external_msg_id 插一条占位收件
     * （原文先不放），撞键说明这条已处理过，直接返回已存在的那条；抢到的那条再跑 AI 解析并回填。
     *
     * @return 与 {@link #save} 同结构的展示结果，额外带 {@code duplicate=true}（重复投递）与 {@code id}
     */
    public Map<String, Object> submitAsUserClaiming(SubmitRequest request, Long userId) {
        if (StrUtil.isBlank(request.externalMsgId())) {
            // 没有去重键就走普通落库（例如手工触发 / 无消息号的平台）
            return save(request, userId);
        }
        if (StrUtil.isBlank(request.rawText()) && StrUtil.isBlank(request.fileIds())) {
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_CONFIGURATION.getCode(), "请粘贴文字或拖入文件");
        }
        Long tenant = ChannelTenantContext.tenantId();
        String msgId = request.externalMsgId().trim();
        // ① 抢占：插占位（status='parsing'，解析完成前不出现在待确认列表）。
        //    撞 uk_inbox_external_msg 时区分两种情况：
        //      - 已存在的行是「正在解析」且已卡在那超过 STALE_PARSING_MINUTES 分钟（进程崩溃 / 超时残留）→ 视为可重抢：
        //        把它软删释放 active_external_msg_id，再重试插入；
        //      - 否则视为已处理（duplicate=true）。
        Long claimedId = claimPlaceholder(request, userId, tenant, msgId);
        if (claimedId == null) {
            Map<String, Object> existing = new LinkedHashMap<>();
            existing.put("duplicate", true);
            Long existingId = jdbcTemplate.queryForList(
                            "SELECT id FROM channel_inbox_item WHERE tenant_id=? AND external_msg_id=? AND deleted=0 ORDER BY id LIMIT 1",
                            Long.class, tenant, msgId)
                    .stream().findFirst().orElse(null);
            existing.put("id", existingId);
            return existing;
        }
        // ② 抢占成功：先把原文补进去（即便后面解析失败，这条收件也有内容），再做 AI 解析并回填卡片。
        String raw = StrUtil.maxLength(StrUtil.trimToNull(request.rawText()), 20000);
        String text;
        try {
            String fileText = extractFileText(request.fileIds());
            text = StrUtil.maxLength(
                    StrUtil.isBlank(fileText) ? raw : (StrUtil.nullToDefault(raw, "") + "\n" + fileText).trim(), 20000);
        } catch (RuntimeException error) {
            text = raw;
        }
        // 先落原文，避免解析异常时占位行空白
        jdbcTemplate.update("UPDATE channel_inbox_item SET raw_text=?, file_ids=? WHERE id=? AND tenant_id=?",
                text, request.fileIds(), claimedId, tenant);
        try {
            Parse parse = parse(text, request.fileIds());
            jdbcTemplate.update("UPDATE channel_inbox_item SET status='pending_confirm', matched_opportunity_id=?,"
                            + " matched_project_id=?, ai_confidence=?, parsed_payload=? WHERE id=? AND tenant_id=?",
                    parse.opportunityId(), parse.projectId(), parse.confidence(),
                    parse.payloadJson(), claimedId, tenant);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("id", claimedId);
            result.put("duplicate", false);
            result.put("matchedOpportunityId", parse.opportunityId());
            result.put("matchedOpportunityName", parse.opportunityName());
            result.put("confidence", parse.confidence());
            result.put("cards", parse.cards());
            result.put("degraded", parse.degraded());
            return result;
        } catch (RuntimeException error) {
            // 解析失败：保留原文，状态置 'failed' 并软删（生成列 active_external_msg_id 变 NULL，释放去重键），
            // 让平台重投能重新占键进来；随后抛 503 让平台按退避重试。
            log.warn("[submitAsUserClaiming][占位 {} 解析失败，标记 failed 并释放去重键]", claimedId, error);
            jdbcTemplate.update("UPDATE channel_inbox_item SET status='failed', deleted=b'1', updater=? WHERE id=? AND tenant_id=?",
                    String.valueOf(userId), claimedId, tenant);
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_CONFIGURATION.getCode(),
                    "INBOX_PARSE_RETRY");
        }
    }

    /** 「解析中」占位卡住超过多少分钟视为可重抢（进程崩溃 / 超时残留） */
    private static final int STALE_PARSING_MINUTES = 10;

    /**
     * 抢占占位：成功返回新行 id；撞键且不可重抢返回 null（调用方按 duplicate 处理）。
     * 撞键但对方是超时的 parsing 残留时，软删残留下再插一次。
     */
    private Long claimPlaceholder(SubmitRequest request, Long userId, Long tenant, String msgId) {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                org.springframework.jdbc.support.GeneratedKeyHolder keys = new org.springframework.jdbc.support.GeneratedKeyHolder();
                jdbcTemplate.update(connection -> {
                    java.sql.PreparedStatement ps = connection.prepareStatement(
                            "INSERT INTO channel_inbox_item(source_channel, submitter_user_id, status, external_msg_id,"
                                    + " creator, updater, tenant_id) VALUES(?,?, 'parsing', ?,?,?,?)",
                            java.sql.Statement.RETURN_GENERATED_KEYS);
                    ps.setString(1, StrUtil.blankToDefault(request.sourceChannel(), "web"));
                    ps.setObject(2, userId);
                    ps.setString(3, msgId);
                    ps.setString(4, String.valueOf(userId));
                    ps.setString(5, String.valueOf(userId));
                    ps.setLong(6, tenant);
                    return ps;
                }, keys);
                Number key = keys.getKey();
                if (key == null) {
                    throw new IllegalStateException("收件占位写入后没有拿到主键");
                }
                return key.longValue();
            } catch (org.springframework.dao.DuplicateKeyException duplicate) {
                // 撞键：若是超时卡住的 parsing 残留，软删它释放去重键后重试一次（FOR UPDATE 防止与重投并发互抢）
                int reclaimed = jdbcTemplate.update(
                        "UPDATE channel_inbox_item SET deleted=b'1', status='failed', updater='reclaim'"
                                + " WHERE tenant_id=? AND external_msg_id=? AND deleted=0 AND status='parsing'"
                                + " AND create_time < DATE_SUB(NOW(), INTERVAL ? MINUTE)",
                        tenant, msgId, STALE_PARSING_MINUTES);
                if (reclaimed == 0) {
                    return null;
                }
                // 抢占到残留并软删后，循环重试插入一次
            }
        }
        return null;
    }

    /**
     * 四期修复：这里**故意不加 @Transactional**。
     *
     * <p>问题出在原来的写法：`submit` 整个方法在一个事务里，AI 拆解（{@code llmClient.callForJson}）
     * 在里面发起 AgentScope 运行；而运行那边的 {@code conversations.createOrUpdate} 要对
     * 同一个会话行 `SELECT ... FOR UPDATE`。于是两边互相等待，实测报
     * {@code Lock wait timeout exceeded}（50 秒），投递只能降级成原文。
     *
     * <p>现在顺序是：读附件文字 → 调 AI 拆解（都不开事务）→ 最后用极短的事务只写一条收件记录。
     * AI 调用期间没有任何行锁，pipe 那边也就不会被卡住。
     */
    private Map<String, Object> save(SubmitRequest request, Long actor) {
        if (StrUtil.isBlank(request.rawText()) && StrUtil.isBlank(request.fileIds())) {
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_CONFIGURATION.getCode(), "请粘贴文字或拖入文件");
        }
        String raw = StrUtil.maxLength(StrUtil.trimToNull(request.rawText()), 20000);
        // 拖进来的图片 / PDF：先转成文字再和粘贴的文本拼在一起拆解（无看图模型时静默跳过）
        String fileText = extractFileText(request.fileIds());
        String text = StrUtil.maxLength(
                StrUtil.isBlank(fileText) ? raw : (StrUtil.nullToDefault(raw, "") + "\n" + fileText).trim(), 20000);

        // AI 拆解在事务外（见方法注释），期间不持有任何行锁
        Parse parse = parse(text, request.fileIds());
        // 只有写这一条收件记录时才开短事务
        // 用 KeyHolder 取主键：LAST_INSERT_ID() 只在同一条连接上有效，
        // 拆成两次调用后可能落到不同连接，取回来就是错的（会把上一条记录当成刚插的）。
        org.springframework.transaction.support.TransactionCallback<Long> insert = status -> {
            org.springframework.jdbc.support.GeneratedKeyHolder keys =
                    new org.springframework.jdbc.support.GeneratedKeyHolder();
            jdbcTemplate.update(connection -> {
                java.sql.PreparedStatement ps = connection.prepareStatement(
                        "INSERT INTO channel_inbox_item(source_channel, submitter_user_id, raw_text, file_ids,"
                                + " matched_opportunity_id, matched_project_id, ai_confidence, parsed_payload, status,"
                                + " external_msg_id, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,'pending_confirm',?,?,?,?)",
                        java.sql.Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, StrUtil.blankToDefault(request.sourceChannel(), "web"));
                ps.setObject(2, actor);
                ps.setString(3, text);
                ps.setString(4, request.fileIds());
                ps.setObject(5, parse.opportunityId());
                ps.setObject(6, parse.projectId());
                ps.setObject(7, parse.confidence());
                ps.setString(8, parse.payloadJson());
                ps.setString(9, StrUtil.blankToDefault(request.externalMsgId(), null));
                ps.setString(10, String.valueOf(actor));
                ps.setString(11, String.valueOf(actor));
                ps.setLong(12, ChannelTenantContext.tenantId());
                return ps;
            }, keys);
            Number key = keys.getKey();
            if (key == null) {
                throw new IllegalStateException("收件记录写入后没有拿到主键");
            }
            return key.longValue();
        };
        Long id = transactionTemplate != null
                ? transactionTemplate.execute(insert)
                : insert.doInTransaction(null);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("matchedOpportunityId", parse.opportunityId());
        result.put("matchedOpportunityName", parse.opportunityName());
        result.put("confidence", parse.confidence());
        result.put("cards", parse.cards());
        result.put("degraded", parse.degraded());
        return result;
    }

    /** 待确认收件箱列表 */
    /**
     * 待确认收件箱列表。
     *
     * <p>这里是 JdbcTemplate 直查，不走 MyBatis 数据权限拦截器，所以要在 SQL 里自己做可见性：
     * 普通员工只看自己投递的（聊天记录属于私人沟通），总控看全部；认领到某个商机后，
     * 该商机的可见人也能看到（便于协作处理）。
     */
    public List<Map<String, Object>> list(String status) {
        businessGuard.requirePermission("channel:inbox:query");
        boolean secret = businessGuard.hasPermission("channel:finance:secret");
        Long actor = businessGuard.actor();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT i.id, i.source_channel, i.submitter_user_id, i.raw_text, i.file_ids,"
                        + " i.matched_opportunity_id, i.matched_project_id, i.ai_confidence, i.parsed_payload,"
                        + " i.status, i.create_time, op.name AS opportunity_name"
                        + " FROM channel_inbox_item i"
                        + " LEFT JOIN channel_opportunity op ON op.id=i.matched_opportunity_id AND op.tenant_id=i.tenant_id"
                        + " AND op.deleted=0"
                        + " WHERE i.tenant_id=? AND i.deleted=0 AND (? IS NULL OR i.status=?)"
                        // status 为空（看全部待确认）时排除仍在解析中的占位（'parsing'）
                        + " AND (i.status <> 'parsing' OR ? IS NOT NULL)"
                        + " AND (? OR i.submitter_user_id=? OR (i.matched_opportunity_id IS NOT NULL AND "
                        + businessGuard.visibility("op", false) + "))"
                        + " ORDER BY i.create_time DESC, i.id DESC LIMIT 200",
                ChannelTenantContext.tenantId(), status, status, status, secret, actor);
        // 四维脱敏：本单不是商务也不是财务关系时，抹空财务 / 欠款卡片金额并关掉「入库」按钮
        ChannelInboxSupport.maskFinanceCards(rows, actor, secret, accessContext);
        return rows;
    }

    /**
     * 已经处理掉的收件（已入库 / 已忽略），最近 N 条。
     *
     * <p>为什么要有：收件箱列表只列待确认，一按「忽略」那条就凭空消失，谁也说不清当时处理没处理、
     * 是不是被误点掉的。这里给一段只读的「我最近处理过的」：只列自己这条线上动过的
     * （入库人/忽略人是当前账号），别人的处理记录不展示——收件原文可能带报价与客户，不需要给旁人看。
     */
    public List<Map<String, Object>> handled(int limit) {
        businessGuard.requirePermission("channel:inbox:query");
        Long actor = businessGuard.actor();
        int size = Math.max(1, Math.min(limit, 50));
        return jdbcTemplate.queryForList("SELECT i.id, i.source_channel, i.submitter_user_id, i.raw_text, i.status,"
                        + " i.matched_opportunity_id, i.create_time, i.update_time, op.name AS opportunity_name"
                        + " FROM channel_inbox_item i"
                        + " LEFT JOIN channel_opportunity op ON op.id=i.matched_opportunity_id AND op.tenant_id=i.tenant_id"
                        + " AND op.deleted=0"
                        + " WHERE i.tenant_id=? AND i.deleted=0 AND i.status IN ('adopted','ignored') AND i.updater=?"
                        + " ORDER BY i.update_time DESC, i.id DESC LIMIT ?",
                ChannelTenantContext.tenantId(), String.valueOf(actor), size);
    }

    /** 忽略一条 */
    @Transactional(rollbackFor = Exception.class)
    public void ignore(Long id) {
        businessGuard.requirePermission("channel:inbox:ignore");
        boolean secret = businessGuard.hasPermission("channel:finance:secret");
        // 只能忽略自己投递的（总控可忽略任意）；与 list() 的可见口径保持一致
        int updated = jdbcTemplate.update("UPDATE channel_inbox_item SET status='ignored', updater=?, update_time=NOW()"
                        + " WHERE id=? AND tenant_id=? AND deleted=0 AND status='pending_confirm'"
                        + " AND (? OR submitter_user_id=?)",
                String.valueOf(businessGuard.actor()), id, ChannelTenantContext.tenantId(),
                secret, businessGuard.actor());
        if (updated != 1) {
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_STATE.getCode(),
                    "这条已经处理过了，或不是你投递的，刷新看看");
        }
    }

    /**
     * 只转写附件，不落库（四期：对话输入框上传附件后，先把文字取回来再发进对话）。
     *
     * <p>不做 AI 拆解，只做「文件 → 文字」，响应快，用户能立刻看到助手读到了什么。
     */
    public Map<String, Object> extract(String fileIds) {
        businessGuard.requirePermission("channel:inbox:create");
        List<Long> ids = parseIds(fileIds).subList(0, Math.min(parseIds(fileIds).size(), 5));
        List<Map<String, Object>> files = new ArrayList<>();
        StringBuilder all = new StringBuilder();
        for (Long fileId : ids) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("fileId", fileId);
            // 不是自己传的文件：明确拒绝，而不是静默返回空正文（否则调用方以为「读不出内容」）
            if (!isMyUpload(fileId)) {
                item.put("name", "");
                item.put("chars", 0);
                item.put("text", "");
                item.put("empty", true);
                item.put("denied", true);
                files.add(item);
                continue;
            }
            String text = textOf(fileId);
            item.put("name", queryFileName(fileId));
            item.put("chars", text.length());
            item.put("text", StrUtil.maxLength(text, 12000));
            item.put("empty", StrUtil.isBlank(text));
            files.add(item);
            if (StrUtil.isNotBlank(text)) {
                all.append(text).append('\n');
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("files", files);
        result.put("text", StrUtil.maxLength(all.toString().trim(), 20000));
        result.put("total", ids.size());
        result.put("emptyCount", files.stream().filter(f -> Boolean.TRUE.equals(f.get("empty"))).count());
        return result;
    }

    /**
     * 附件转文字：图片与 PDF 走看图模型，Excel / Word / 纯文本走本地解析。
     * 任一环节不可用都静默跳过（返回空串），不让投递失败。
     *
     * <p>四期修复：原来只处理图片 / PDF / Excel / Word，{@code .txt} 直接被跳过，
     * 于是「上传会议转写.txt」等于没传——AI 收到空正文，只能降级出一条「(附件)」。
     */
    private String extractFileText(String fileIds) {
        List<Long> ids = parseIds(fileIds);
        if (ids.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (Long fileId : ids.subList(0, Math.min(ids.size(), 5))) {
            String plain = textOf(fileId);
            if (StrUtil.isNotBlank(plain)) {
                text.append(plain).append('\n');
            }
        }
        return StrUtil.maxLength(text.toString().trim(), 12000);
    }

    /**
     * 把单个附件转成文字（供收件与对话共用）。
     *
     * <p>按 MIME 分流：图片 / PDF → 看图模型；Excel / CSV → 表格解析；
     * Word → docx 抽取；其余文本类（txt / md / json / xml…）直接按 UTF-8 读。
     *
     * @param fileId infra_file 编号
     * @return 转写文本；读不到返回空串（调用方据此判断「这个附件没内容」）
     */
    public String textOf(Long fileId) {
        if (fileId == null || fileService == null) {
            return "";
        }
        try {
            // 四期安全修复：原来只按编号查 infra_file 就读正文，编号是自增的，
            // 逐个遍历就能把别人上传的合同、发票转写出来。这里先确认「文件是我传的」。
            // （extract 中已先判一次并给出明确提示，这里再兜一次，submit 走的就是这里。）
            if (!isMyUpload(fileId)) {
                return "";
            }
            String name = queryFileName(fileId);
            String type = queryFileType(fileId).toLowerCase();
            // 浏览器 / 系统给的 MIME 常是 application/octet-stream，此时退回按扩展名判
            if (type.isBlank() || type.contains("octet-stream")) {
                type = mimeFromName(name);
            }
            if (type.contains("image") || type.contains("pdf")) {
                if (visionRecognizer == null) {
                    return "";
                }
                // 看图模型：转写图中的聊天/单据文字
                var result = visionRecognizer.recognize(fileId, "inbox-file-text.system.md",
                        "把这个附件里的文字完整转写出来。", InboxFileText.class);
                return result.recognized() && result.data() != null ? StrUtil.nullToDefault(result.data().text(), "") : "";
            }
            if (type.contains("sheet") || type.contains("excel") || type.contains("csv")) {
                return StrUtil.nullToDefault(
                        DocxTextExtractor.spreadsheetText(jdbcTemplate, fileService, fileId), "");
            }
            if (type.contains("word") || type.contains("document")) {
                return StrUtil.nullToDefault(
                        DocxTextExtractor.docxText(jdbcTemplate, fileService, fileId), "");
            }
            // 纯文本类（含 txt / md / log / json 等，以及上面兜底判出来的文本扩展名）
            if (type.startsWith("text/") || isPlainText(type, name)) {
                return DocxTextExtractor.plainText(jdbcTemplate, fileService, fileId);
            }
        } catch (RuntimeException error) {
            // 单个附件识别失败不影响其它附件与整体投递
        }
        return "";
    }

    /**
     * 这个附件是不是当前登录人上传的（总控可读全部）。
     *
     * <p>{@code infra_file} 没有租户列，只能靠 {@code creator} 判归属；
     * 总控（{@code channel:finance:secret}）是唯一需要跨人读附件的角色（协作处理他人收件）。
     */
    private boolean isMyUpload(Long fileId) {
        Long actor = businessGuard.actor();
        if (actor == null) {
            return false;
        }
        if (businessGuard.hasPermission("channel:finance:secret")) {
            return true;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM infra_file WHERE id=? AND deleted=0 AND creator=?",
                Integer.class, fileId, String.valueOf(actor));
        return count != null && count > 0;
    }

    private String queryFileName(Long fileId) {
        Object name = jdbcTemplate.queryForList(
                        "SELECT name FROM infra_file WHERE id=? AND deleted=0", Object.class, fileId)
                .stream().findFirst().orElse(null);
        return name == null ? "" : String.valueOf(name);
    }

    private String queryFileType(Long fileId) {
        Object mime = jdbcTemplate.queryForList(
                        "SELECT type FROM infra_file WHERE id=? AND deleted=0", Object.class, fileId)
                .stream().findFirst().orElse(null);
        return mime == null ? "" : String.valueOf(mime);
    }

    /** 按扩展名兜底判 MIME（只在原始 type 缺失 / 是 octet-stream 时使用） */
    private static String mimeFromName(String name) {
        return ChannelInboxSupport.mimeFromName(name);
    }

    private static boolean isPlainText(String type, String name) {
        return ChannelInboxSupport.isPlainText(type, name);
    }

    private static List<Long> parseIds(String fileIds) {
        return ChannelInboxSupport.parseIds(fileIds);
    }

    /** 附件转写结果 */
    public record InboxFileText(String text) {
    }

    /**
     * AI 拆解。失败时降级为「整段原文一条跟进候选」，不阻断投递。
     */
    private Parse parse(String text, String fileIds) {
        List<Map<String, Object>> cards = new ArrayList<>();
        Long opportunityId = null;
        Long projectId = null;
        String opportunityName = null;
        Double confidence = null;
        // 候选项目：给模型的是租户内活跃商机的名称（够了，不塞全部数据）
        Map<Long, String> candidates = new LinkedHashMap<>();
        // 四期（P-14）：原来把全租户最近 80 个商机名一次性发给模型，而模型给出的匹配结果
        // 会回显给投递人——等于通过这个接口能看到别人在谈什么项目。
        // 只给「当前账号可见范围内」的商机做候选。
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT op.id, op.name FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                        + " AND op.stage NOT IN ('lost') AND " + businessGuard.visibility("op", false)
                        + " ORDER BY op.update_time DESC LIMIT 80", ChannelTenantContext.tenantId())) {
            candidates.put(((Number) row.get("id")).longValue(), (String) row.get("name"));
        }

        boolean degraded = true;
        // 四期修复：原来要求「候选商机非空」才调模型，空库时永远拆不出卡片
        if (StrUtil.isNotBlank(text)) {
            // 四期修复：这里没设调用方上下文，agentType() 会兜底成 assistant——
            // 用的是带工具的通用助手定义（加载慢、提示词也不对）。按拆单专用智能体走。
            var guard = com.company.sales.module.agent.service.ai.guard.AfvAiGuard.class;
            com.company.sales.module.agent.service.ai.guard.AfvAiGuard.setContext(
                    new com.company.sales.module.agent.service.ai.guard.AfvAiGuard.CallContext(
                            AGENT_INBOX_PARSE, null, null, null));
            try {
                var call = llmClient.callForJson(prompt(candidates), text, InboxParse.class);
                if (call != null && call.value() != null) {
                    // 四期修复：原来「没认出商机」会把整份拆解一起丢掉，退化成一条原文。
                    // 实际场景里大量投递本来就不归属某个已建商机（新线索、会议记录），
                    // 这类恰恰更需要拆出卡片让人看。所以：认不出商机 → 置空，卡片照留。
                    Long matched = call.value().opportunityId();
                    if (matched != null && candidates.containsKey(matched)) {
                        opportunityId = matched;
                        opportunityName = candidates.get(matched);
                        confidence = call.value().confidence();
                    } else {
                        confidence = 0D;
                    }
                    if (call.value().cards() != null) {
                        for (InboxParse.Card card : call.value().cards()) {
                            if (card != null) {
                                cards.add(toCard(card));
                            }
                        }
                    }
                    degraded = cards.isEmpty();
                }
            } catch (RuntimeException error) {
                degraded = true;
            } finally {
                com.company.sales.module.agent.service.ai.guard.AfvAiGuard.clearContext();
            }
        }
        if (cards.isEmpty()) {
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("kind", "follow_up");
            // 四期修复：原来正文为空时标题填「（附件）」，用户看到的等于什么都没拆。
            // 现在给出明确的「原文太长 / 读不出内容」提示，让用户知道该补什么。
            String fallbackTitle = StrUtil.isNotBlank(text)
                    ? StrUtil.maxLength(text, 60)
                    : "附件里没读到文字（可能是扫描件或图片，请在下方补一句摘要）";
            card.put("title", fallbackTitle);
            card.put("content", StrUtil.nullToDefault(text, ""));
            card.put("checked", true);
            cards.add(card);
        }
        JSONArray array = new JSONArray(cards);
        return new Parse(opportunityId, projectId, opportunityName, confidence, array.toString(), cards, degraded);
    }

    private static Map<String, Object> toCard(InboxParse.Card card) {
        return ChannelInboxSupport.toCard(card);
    }

    private static String prompt(Map<Long, String> candidates) {
        return ChannelInboxSupport.prompt(candidates);
    }

    /** 入参 */
    public record SubmitRequest(String rawText, String fileIds, String sourceChannel, String externalMsgId) {
    }

    /** AI 输出结构（Jackson 反序列化需要可见，故为 public） */
    public record InboxParse(Long opportunityId, Double confidence, List<Card> cards) {
        public record Card(String kind, String title, String content, java.math.BigDecimal amount,
                           java.time.LocalDate dueDate) {
        }
    }

    /** 拆解结果 */
    record Parse(Long opportunityId, Long projectId, String opportunityName, Double confidence,
                 String payloadJson, List<Map<String, Object>> cards, boolean degraded) {
    }
}
