package com.company.sales.module.agent.service.ai.agentscope.workspace;

import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.entity.ai.AgentWorkspaceEntry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;

/**
 * 智能体工作空间正文读写。
 *
 * <p>当前仅保留数据库内联与本地文件两种降级存储；对象存储（S3）能力在移植阶段被移除，
 * 后续如需接入对象存储再补回。</p>
 */
@Component
@Slf4j
public class AgentWorkspacePayloadService {

    private final Path defaultLocalRoot;

    public AgentWorkspacePayloadService(
            @Value("${app.agent-workspace.local-base-path:./data/agent-workspace}") String localPath) {
        this.defaultLocalRoot = Path.of(localPath).toAbsolutePath().normalize();
    }

    public AgentWorkspaceStoredPayload write(String payload, AgentWorkspaceLocation location) {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        String sha256 = sha256(bytes);
        return switch (location.backendType()) {
            case AgentWorkspaceBackend.DATABASE -> new AgentWorkspaceStoredPayload(
                    location.backendType(), null, null, null, payload, sha256, bytes.length);
            case AgentWorkspaceBackend.LOCAL -> writeLocal(bytes, location, sha256);
            default -> throw new BusinessException("暂不支持的对象存储工作空间后端: " + location.backendType());
        };
    }

    public String read(AgentWorkspaceEntry entry) {
        return read(new AgentWorkspaceStoredPayload(
                entry.getBackendType(),
                entry.getStorageConfigId(),
                entry.getLocalPath(),
                entry.getContentRef(),
                entry.getPayload(),
                entry.getContentSha256(),
                entry.getContentSize() == null ? 0 : entry.getContentSize()));
    }

    public String read(AgentWorkspaceStoredPayload stored) {
        return switch (stored.backendType()) {
            case AgentWorkspaceBackend.DATABASE -> requirePayload(stored.databasePayload());
            case AgentWorkspaceBackend.LOCAL -> readLocal(stored);
            default -> throw new BusinessException("暂不支持的对象存储工作空间后端: " + stored.backendType());
        };
    }

    public void delete(AgentWorkspaceStoredPayload stored) {
        if (stored == null || stored.contentRef() == null) {
            return;
        }
        if (!AgentWorkspaceBackend.LOCAL.equals(stored.backendType())) {
            return;
        }
        try {
            Files.deleteIfExists(resolveLocal(stored.localPath(), stored.contentRef()));
        } catch (Exception failure) {
            log.warn("清理智能体工作空间正文失败 [backend={}, ref={}]: {}",
                    stored.backendType(), stored.contentRef(), failure.getMessage());
        }
    }

    public void verify(AgentWorkspaceStoredPayload stored) {
        byte[] bytes = read(stored).getBytes(StandardCharsets.UTF_8);
        if (!stored.sha256().equals(sha256(bytes)) || stored.size() != bytes.length) {
            throw new BusinessException("智能体工作空间正文校验失败");
        }
    }

    public Path resolveLocalRoot(String configuredPath) {
        return configuredPath == null || configuredPath.isBlank()
                ? defaultLocalRoot
                : Path.of(configuredPath).toAbsolutePath().normalize();
    }

    private AgentWorkspaceStoredPayload writeLocal(
            byte[] bytes,
            AgentWorkspaceLocation location,
            String sha256) {
        Path root = resolveLocalRoot(location.localPath());
        String relative = objectKey("objects");
        Path target = resolveLocal(root.toString(), relative);
        try {
            Files.createDirectories(target.getParent());
            Path temporary = Files.createTempFile(target.getParent(), ".workspace-", ".tmp");
            Files.write(temporary, bytes);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return new AgentWorkspaceStoredPayload(
                    AgentWorkspaceBackend.LOCAL,
                    null,
                    root.toString(),
                    relative,
                    null,
                    sha256,
                    bytes.length);
        } catch (IOException failure) {
            throw new BusinessException("写入本地智能体工作空间失败: " + failure.getMessage());
        }
    }

    private String readLocal(AgentWorkspaceStoredPayload stored) {
        try {
            return Files.readString(resolveLocal(stored.localPath(), stored.contentRef()), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new BusinessException("读取本地智能体工作空间失败: " + failure.getMessage());
        }
    }

    private Path resolveLocal(String configuredRoot, String contentRef) {
        if (contentRef == null || contentRef.isBlank()) {
            throw new BusinessException("本地智能体工作空间正文引用为空");
        }
        Path root = resolveLocalRoot(configuredRoot);
        Path target = root.resolve(contentRef).normalize();
        if (!target.startsWith(root)) {
            throw new BusinessException("非法的智能体工作空间正文路径");
        }
        return target;
    }

    private String objectKey(String prefix) {
        LocalDate today = LocalDate.now();
        return prefix + "/" + today.getYear() + "/" + String.format("%02d", today.getMonthValue())
                + "/" + UUID.randomUUID().toString().replace("-", "") + ".json";
    }

    private String requirePayload(String payload) {
        if (payload == null) {
            throw new BusinessException("数据库中的智能体工作空间正文为空");
        }
        return payload;
    }

    public static String sha256(byte[] value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    public static String sha256(String value) {
        return sha256(value.getBytes(StandardCharsets.UTF_8));
    }
}
