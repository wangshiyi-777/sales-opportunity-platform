package com.company.sales.module.agent.service.ai;

import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.controller.ai.vo.AiMultimodalInputVO;
import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.service.ai.agentscope.message.AgentScopeMessageMapper;
import com.company.sales.module.agent.service.ai.provider.AiProviderService;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.ChatModelBase;
import io.agentscope.core.model.ChatResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * 「探测看图」：验证某个模型能不能真正读图，并把结果写回模型能力。
 *
 * <p>发一张代码生成的 64x64 纯色 PNG（base64 传输）加一句「这张图是什么颜色」，
 * 只发一次极小请求。能拿到文本回复即视为支持视觉，写回
 * {@code multimodalInputTypes=["image"]}、{@code multimodalInputTransports={image:[base64]}}、
 * {@code supportVision=true}；模型拒图/报错/密钥余额问题则不改库，只返回失败说明。
 *
 * <p>写法对齐 {@link AiModelStructuredOutputProbe}。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiModelVisionProbe {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final int IMAGE_SIZE = 64;
    private static final String PROMPT = "这张图片是什么颜色？只回复一个表示颜色的词。";
    /** AWT 不可用时的兜底：一张 64x64 纯红 PNG 的 base64。 */
    private static final String FALLBACK_PNG_BASE64 =
            "iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAAS0lEQVR42u3PQQkAAAgAsetfWiP4"
                    + "FgYrsKZeS0BAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEDgsqnc"
                    + "8OJg6Ln3AAAAAElFTkSuQmCC";

    private static final byte[] PROBE_PNG = createProbePng();

    private final AiModelService aiModelService;
    private final AiProviderService aiProviderService;
    private final AgentScopeMessageMapper messageMapper;

    /** 探测结果：是否支持看图 + 说明 + 当前（或写回后）的输入类型。 */
    public record VisionProbeResult(boolean accepted, String detail, List<String> multimodalInputTypes) {
    }

    /** 探测并把结果写回模型（成功才写）。 */
    public VisionProbeResult probeAndSave(Long modelId) {
        AiModel model = aiModelService.getById(modelId);
        if (model == null) {
            throw new BusinessException(404, "AI模型不存在");
        }
        if (model.getModelType() != null && model.getModelType() != 1) {
            throw new BusinessException(400, "只有「文本对话」模型才能探测看图能力");
        }
        VisionProbeResult result = probe(model);
        if (result.accepted()) {
            aiModelService.updateMultimodalCapabilities(
                    modelId,
                    List.of(AiModelMultimodalCapabilities.TYPE_IMAGE),
                    Map.of(AiModelMultimodalCapabilities.TYPE_IMAGE,
                            List.of(AiModelMultimodalCapabilities.TRANSPORT_BASE64)),
                    true);
        }
        return result;
    }

    public VisionProbeResult probe(AiModel model) {
        List<String> existingTypes = model.getMultimodalInputTypes() == null
                ? List.of()
                : List.copyOf(model.getMultimodalInputTypes());
        try {
            List<Msg> messages = messageMapper.toUserMessages(PROMPT, List.of(probeImage()));
            ChatModelBase chatModel = aiProviderService.createAgentScopeModel(model);
            String text = call(chatModel, messages);
            if (text.isBlank()) {
                return new VisionProbeResult(false,
                        "模型没有返回任何文本内容，可能不支持图片输入。", existingTypes);
            }
            return new VisionProbeResult(true,
                    "模型成功读取图片并返回：" + truncate(text),
                    List.of(AiModelMultimodalCapabilities.TYPE_IMAGE));
        } catch (Exception failure) {
            return new VisionProbeResult(false,
                    "模型无法处理图片输入（可能不支持视觉，或密钥/余额问题）：" + rootMessage(failure),
                    existingTypes);
        }
    }

    private static String call(ChatModelBase chatModel, List<Msg> messages) {
        StringBuilder text = new StringBuilder();
        List<ChatResponse> responses = chatModel.stream(messages, List.of(), null)
                .collectList()
                .block(TIMEOUT);
        if (responses != null) {
            for (ChatResponse response : responses) {
                for (ContentBlock block : response.getContent()) {
                    if (block instanceof TextBlock textBlock) {
                        text.append(textBlock.getText());
                    }
                }
            }
        }
        return text.toString().trim();
    }

    private static AiMultimodalInputVO probeImage() {
        AiMultimodalInputVO input = new AiMultimodalInputVO();
        input.setId("vision-probe-image");
        input.setName("vision-probe.png");
        input.setInputType(AiModelMultimodalCapabilities.TYPE_IMAGE);
        input.setMimeType("image/png");
        input.setTransport(AiModelMultimodalCapabilities.TRANSPORT_BASE64);
        input.setData(Base64.getEncoder().encodeToString(PROBE_PNG));
        input.setSize((long) PROBE_PNG.length);
        return input;
    }

    private static byte[] createProbePng() {
        try {
            BufferedImage image = new BufferedImage(IMAGE_SIZE, IMAGE_SIZE, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = image.createGraphics();
            try {
                graphics.setColor(Color.RED);
                graphics.fillRect(0, 0, IMAGE_SIZE, IMAGE_SIZE);
            } finally {
                graphics.dispose();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (Throwable failure) {
            log.warn("[AiModelVisionProbe] 生成探测图片失败，使用内置常量: {}", failure.toString());
            return Base64.getDecoder().decode(FALLBACK_PNG_BASE64);
        }
    }

    private static String rootMessage(Throwable failure) {
        Throwable root = failure;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
        return truncate(message);
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 300 ? value : value.substring(0, 300) + "…";
    }
}
