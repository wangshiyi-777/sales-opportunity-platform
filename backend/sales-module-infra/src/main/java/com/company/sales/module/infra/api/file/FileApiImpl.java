package com.company.sales.module.infra.api.file;

import com.company.sales.module.infra.dal.dataobject.file.FileDO;
import com.company.sales.module.infra.service.file.FileService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

/**
 * 文件 API 实现类
 *
 * @author 渠道商机管理平台
 */
@Slf4j
@Service
@Validated
public class FileApiImpl implements FileApi {

    @Resource
    private FileService fileService;

    @Override
    public String createFile(byte[] content, String name, String directory, String type) {
        return fileService.createFile(content, name, directory, type);
    }

    @Override
    public String presignGetUrl(String url, Integer expirationSeconds) {
        return fileService.presignGetUrl(url, expirationSeconds);
    }

    @Override
    public com.company.sales.module.infra.dal.dataobject.file.FileDO getFile(Long id) {
        return id == null ? null : fileService.getFile(id);
    }

    @Override
    public byte[] getFileContent(Long id) {
        if (id == null) {
            return null;
        }
        try {
            FileDO file = fileService.getFile(id);
            if (file == null) {
                return null;
            }
            return fileService.getFileContent(file.getConfigId(), file.getPath());
        } catch (Exception error) {
            log.warn("[getFileContent][读取文件内容失败：id={}, {}]", id, error.getMessage());
            return null;
        }
    }

}
