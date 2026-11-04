package com.company.sales.module.channel.service.ai;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.service.ai.AiModelService;
import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import com.company.sales.module.agent.controller.ai.vo.AiMultimodalInputVO;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient.JsonCall;
import com.company.sales.module.channel.service.agent.ChannelAgentSystemAccount;
import com.company.sales.module.infra.api.file.FileApi;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 渠道「看图识别」：把上传的发票 / 合同照片交给**支持看图的对话模型**，按固定 JSON 结构读出字段。
 *
 * <p>走的是渠道现有的多模态调用链（{@link ChannelAgentLlmClient} → AgentScope 单轮运行），
 * 不自己拼 HTTP。模型从 {@code afv_ai_model} 里挑：优先默认对话模型，其次任意一个
 * {@code multimodal_input_types} 含 {@code image} 的启用模型。
 *
 * <p><b>降级</b>：没有可用看图模型、文件不是图片、模型不支持该图片的传输方式、调用失败或解析失败，
 * 都**不抛错**——返回 {@code recognized=false} 与一句提示，让上传/登记流程照常继续，由人工填写。
 */
@Slf4j
@Component
public class ChannelVisionRecognizer {

    /** 对话模型类型（{@code afv_ai_model.model_type}） */
    private static final int CHAT_MODEL_TYPE = 1;
    /** 多模态图片输入类型 */
    private static final String TYPE_IMAGE = "image";
    /** 多模态文件输入类型（PDF 走这个） */
    private static final String TYPE_FILE = "file";
    /** 单个文件大小上限（与多模态 base64 上限一致），超过就提示压缩 */
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    /** 提示词资源目录 */
    private static final String PROMPT_DIR = "prompts/vision/";
    /** 日期串里的年 / 月 / 日（分隔符兼容 - / . 年月日） */
    private static final Pattern DATE_PATTERN = Pattern.compile(
            "(\\d{4})\\s*[-/.年]\\s*(\\d{1,2})(?:\\s*[-/.月]\\s*(\\d{1,2}))?");

    /** 没配可用看图模型时的提示（前端直接展示，故写人话） */
    public static final String NO_MODEL_MESSAGE =
            "没有配置支持看图的对话模型，请到「系统管理 › AI 大模型」里配一个能看图的模型后重试；本次请手工填写。";
    /** 识别失败的通用提示 */
    private static final String FAILED_MESSAGE = "看图识别失败，请手工核对填写。";

    @Resource
    private AiModelService modelService;
    @Resource
    private ChannelAgentLlmClient llmClient;
    @Resource
    private ChannelAgentSystemAccount systemAccount;
    @Resource
    private FileApi fileApi;
    @Resource
    private JdbcTemplate jdbcTemplate;

    /**
     * 识别一张图片。
     *
     * @param fileId         图片文件编号（infra_file）
     * @param promptResource 提示词资源文件名（相对 {@code prompts/vision/}）
     * @param instruction    用户消息（业务指令）
     * @param clazz          解析结果的类型
     * @return 识别结果；不可用时 {@code recognized=false}，绝不抛错
     */
    public <T> Result<T> recognize(Long fileId, String promptResource, String instruction, Class<T> clazz) {
        if (fileId == null) {
            return Result.unavailable("请先上传图片或 PDF。");
        }
        if (!systemAccount.isConfigured()) {
            return Result.unavailable("未配置后台智能体系统账号，暂时无法调用看图模型，请手工填写。");
        }
        Map<String, Object> file = fileRow(fileId);
        if (file == null) {
            return Result.unavailable("找不到上传的文件，请重新上传后再识别。");
        }
        String mimeType = file.get("type") == null ? null : String.valueOf(file.get("type"));
        String inputType = inputTypeForMime(mimeType);
        if (inputType == null) {
            return Result.unavailable("只支持图片或 PDF 文件识别，其它格式请手工填写。");
        }
        AiModel model;
        try {
            model = resolveModel(inputType);
        } catch (RuntimeException error) {
            log.warn("[channel-vision][查询可用模型失败：{}]", error.getMessage());
            return Result.unavailable(NO_MODEL_MESSAGE);
        }
        if (model == null) {
            return Result.unavailable(NO_MODEL_MESSAGE);
        }
        AiMultimodalInputVO input;
        try {
            input = buildInput(model, fileId, file, mimeType, inputType);
        } catch (IllegalArgumentException invalid) {
            return Result.unavailable(invalid.getMessage());
        } catch (RuntimeException error) {
            log.warn("[channel-vision][组装文件输入失败：fileId={}, {}]", fileId, error.getMessage());
            return Result.unavailable(FAILED_MESSAGE);
        }
        if (input == null) {
            return Result.unavailable(FAILED_MESSAGE);
        }
        // 带上调用方标识：它同时是智能体类型，「调用流水」按它归到「看图识别」
        AfvAiGuard.setContext(new AfvAiGuard.CallContext("assistant", "vision_recognition", fileId, null));
        try {
            JsonCall<T> call = llmClient.callForJsonWithImages(
                    loadPrompt(promptResource), instruction, clazz, model.getId(), List.of(input),
                    ChannelAgentLlmClient.BACKGROUND_TIMEOUT_SECONDS);
            if (call.value() == null) {
                return Result.unavailable(FAILED_MESSAGE);
            }
            return Result.recognized(call.value(), model.getName());
        } catch (RuntimeException error) {
            log.warn("[channel-vision][看图识别调用失败：fileId={}, {}]", fileId, error.getMessage());
            return Result.unavailable(FAILED_MESSAGE);
        } finally {
            AfvAiGuard.clearContext();
        }
    }

    /** 挑一个支持该输入类型（image / file）的启用对话模型：优先默认对话模型，其次任意一个。 */
    private AiModel resolveModel(String inputType) {
        AiModel defaultModel = modelService.getDefaultByType(CHAT_MODEL_TYPE);
        if (supportsType(defaultModel, inputType)) {
            return defaultModel;
        }
        List<AiModel> models = modelService.getListByType(CHAT_MODEL_TYPE);
        if (models == null) {
            return null;
        }
        return models.stream().filter(model -> supportsType(model, inputType)).findFirst().orElse(null);
    }

    private static boolean supportsType(AiModel model, String inputType) {
        return model != null
                && Integer.valueOf(1).equals(model.getStatus())
                && model.getMultimodalInputTypes() != null
                && model.getMultimodalInputTypes().contains(inputType);
    }

    /** 图片走 image，PDF（盖章合同扫描件多为 PDF）走 file；其它类型返回 null。 */
    private static String inputTypeForMime(String mimeType) {
        if (StrUtil.isBlank(mimeType)) {
            return null;
        }
        String lower = mimeType.toLowerCase();
        if (lower.startsWith("image/")) {
            return TYPE_IMAGE;
        }
        if (lower.startsWith("application/pdf") || lower.endsWith("/pdf")) {
            return TYPE_FILE;
        }
        return null;
    }

    /**
     * 按模型声明的传输方式组装文件输入：优先 base64（服务端读文件，最可靠），
     * 其次 url（要求文件地址对模型方可达）。文件过大时给出人话提示。
     */
    private AiMultimodalInputVO buildInput(AiModel model, Long fileId, Map<String, Object> file,
                                           String mimeType, String inputType) {
        List<String> transports = model.getMultimodalInputTransports() == null
                ? null : model.getMultimodalInputTransports().get(inputType);

        AiMultimodalInputVO input = new AiMultimodalInputVO();
        input.setId("vision-" + fileId);
        input.setName(TYPE_FILE.equals(inputType) ? "document.pdf" : "image");
        input.setInputType(inputType);
        input.setMimeType(mimeType);
        if (transports != null && transports.contains("base64")) {
            byte[] content = fileApi.getFileContent(fileId);
            if (content == null || content.length == 0) {
                throw new IllegalArgumentException("读取文件内容失败，请重新上传后再识别。");
            }
            if (content.length > MAX_FILE_BYTES) {
                throw new IllegalArgumentException("文件太大（超过 " + (MAX_FILE_BYTES / 1024 / 1024)
                        + "MB），请压缩后再传，或手工填写。");
            }
            input.setTransport("base64");
            input.setData(Base64.getEncoder().encodeToString(content));
            input.setSize((long) content.length);
            return input;
        }
        if (transports != null && transports.contains("url")) {
            String url = file.get("url") == null ? null : String.valueOf(file.get("url"));
            if (StrUtil.isBlank(url)) {
                throw new IllegalArgumentException("文件没有可访问地址，无法识别，请手工填写。");
            }
            input.setTransport("url");
            input.setUrl(url);
            return input;
        }
        throw new IllegalArgumentException("当前模型不支持该文件的传输方式，请到「AI 大模型」里调整后重试；本次请手工填写。");
    }

    private Map<String, Object> fileRow(Long fileId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT type, url FROM infra_file WHERE id=? AND deleted=0", fileId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 从 classpath 读提示词；读不到返回空串，由模型按用户消息作答（仍可能解析出字段）。 */
    private static String loadPrompt(String resource) {
        try (InputStream is = new ClassPathResource(PROMPT_DIR + resource).getInputStream()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException error) {
            log.warn("[channel-vision][加载提示词失败：{}，{}]", resource, error.getMessage());
            return "";
        }
    }

    /**
     * 金额归一化：去掉货币符号、千分位、「元」，把「万」换算成元；解析失败返回 {@code null}。
     * 提示词已要求模型输出「元」数字，这里只做兜底清洗。
     */
    public static BigDecimal normalizeAmount(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        String text = raw.trim()
                .replace(",", "").replace("，", "")
                .replace("¥", "").replace("￥", "")
                .replace("元", "").replace(" ", "").replace("\u00a0", "");
        boolean wan = text.contains("万");
        text = text.replace("万", "");
        if (text.isEmpty()) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(text);
            return wan ? value.multiply(BigDecimal.valueOf(10000)) : value;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    /**
     * 日期归一化：兼容 {@code yyyy-MM-dd}、{@code yyyy/MM/dd}、{@code yyyy.MM.dd}、
     * {@code yyyy年MM月dd日}，以及只到年月的写法（补 01 日）；失败返回 {@code null}。
     */
    public static LocalDate normalizeDate(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        Matcher matcher = DATE_PATTERN.matcher(raw.trim());
        if (!matcher.find()) {
            return null;
        }
        try {
            int year = Integer.parseInt(matcher.group(1));
            int month = Integer.parseInt(matcher.group(2));
            int day = matcher.group(3) == null ? 1 : Integer.parseInt(matcher.group(3));
            return LocalDate.of(year, month, day);
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    /**
     * 看图识别结果。
     *
     * @param recognized 是否有可用模型且识别成功
     * @param message    不可用 / 失败时给用户的提示；成功时为 null
     * @param data       解析出的字段（成功时非空）
     * @param modelName  实际使用的模型显示名（成功时非空）
     */
    public record Result<T>(boolean recognized, String message, T data, String modelName) {

        static <T> Result<T> unavailable(String message) {
            return new Result<>(false, message, null, null);
        }

        static <T> Result<T> recognized(T data, String modelName) {
            return new Result<>(true, null, data, modelName);
        }
    }
}
