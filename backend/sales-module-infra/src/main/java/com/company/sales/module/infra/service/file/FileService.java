package com.company.sales.module.infra.service.file;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.infra.controller.admin.file.vo.file.FileCreateReqVO;
import com.company.sales.module.infra.controller.admin.file.vo.file.FilePageReqVO;
import com.company.sales.module.infra.controller.admin.file.vo.file.FilePresignedUrlRespVO;
import com.company.sales.module.infra.dal.dataobject.file.FileDO;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * 文件 Service 接口
 *
 * @author 渠道商机管理平台
 */
public interface FileService {

    /**
     * 获得文件分页
     *
     * @param pageReqVO 分页查询
     * @return 文件分页
     */
    PageResult<FileDO> getFilePage(FilePageReqVO pageReqVO);

    /**
     * 保存文件，并返回文件的访问路径
     *
     * @param content   文件内容
     * @param name      文件名称，允许空
     * @param directory 目录，允许空
     * @param type      文件的 MIME 类型，允许空
     * @return 文件路径
     */
    String createFile(@NotEmpty(message = "文件内容不能为空") byte[] content,
                      String name, String directory, String type);

    /**
     * 上传文件并**返回文件记录本身**（含编号）。
     *
     * <p>四期（M-6）：业务端（收件箱、验收单）要的是 {@code infra_file} 的数字编号，
     * 而 {@link #createFile(byte[], String, String, String)} 只返回 URL，调用方只能再去翻
     * 「最近 20 条文件记录」按 URL 找回编号——那要求调用方有 {@code infra:file:query}，
     * 实施 / 研发通常没有，而且授权后又能浏览全租户文件。
     *
     * @return 已入库的文件记录（含 id 与 url）
     */
    FileDO createFileReturning(@NotEmpty(message = "文件内容不能为空") byte[] content,
                               String name, String directory, String type);

    /**
     * 生成文件预签名地址信息，用于上传
     *
     * @param name      文件名
     * @param directory 目录
     * @return 预签名地址信息
     */
    FilePresignedUrlRespVO presignPutUrl(@NotEmpty(message = "文件名不能为空") String name,
                                         String directory);
    /**
     * 生成文件预签名地址信息，用于读取
     *
     * @param url 完整的文件访问地址
     * @param expirationSeconds 访问有效期，单位秒
     * @return 文件预签名地址
     */
    String presignGetUrl(String url, Integer expirationSeconds);

    /**
     * 创建文件
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createFile(FileCreateReqVO createReqVO);
    FileDO getFile(Long id);

    /**
     * 删除文件
     *
     * @param id 编号
     */
    void deleteFile(Long id) throws Exception;

    /**
     * 批量删除文件
     *
     * @param ids 编号列表
     */
    void deleteFileList(List<Long> ids) throws Exception;

    /**
     * 获得文件内容
     *
     * @param configId 配置编号
     * @param path     文件路径
     * @return 文件内容
     */
    byte[] getFileContent(Long configId, String path) throws Exception;

    /**
     * 获得文件
     *
     * @param configId 配置编号
     * @param path     文件路径
     * @return 文件
     */
    FileDO getFileByConfigIdAndPath(Long configId, String path);

}
