package com.company.sales.module.infra.controller.app.file;

import cn.hutool.core.io.IoUtil;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.infra.controller.admin.file.vo.file.FileCreateReqVO;
import com.company.sales.module.infra.controller.admin.file.vo.file.FilePresignedUrlRespVO;
import com.company.sales.module.infra.controller.app.file.vo.AppFileUploadReqVO;
import com.company.sales.module.infra.service.file.FileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import static com.company.sales.framework.common.pojo.CommonResult.success;
import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.infra.enums.ErrorCodeConstants.FILE_UPLOAD_FORBIDDEN_TYPE;

@Tag(name = "用户 App - 文件存储")
@RestController
@RequestMapping("/infra/file")
@Validated
@Slf4j
public class AppFileController {

    @Resource
    private FileService fileService;

    @PostMapping("/upload")
    @Operation(summary = "上传文件")
    @Parameter(name = "file", description = "文件附件", required = true,
            schema = @Schema(type = "string", format = "binary"))
    // 安全（F-08）：本项目无会员端 App，本接口不应匿名开放；去掉 @PermitAll，要求登录。
    public CommonResult<String> uploadFile(@Valid AppFileUploadReqVO uploadReqVO) throws Exception {
        MultipartFile file = uploadReqVO.getFile();
        byte[] content = IoUtil.readBytes(file.getInputStream());
        // 安全（F-08）：同 admin 侧一样拒绝 html/svg/xml(可执行) 等类型（详见 FileTypeUtils.isForbiddenUpload）
        if (com.company.sales.module.infra.framework.file.core.utils.FileTypeUtils.isForbiddenUpload(
                content, file.getOriginalFilename())) {
            throw exception(FILE_UPLOAD_FORBIDDEN_TYPE,
                    cn.hutool.core.util.StrUtil.blankToDefault(file.getOriginalFilename(), "该文件"));
        }
        return success(fileService.createFile(content, file.getOriginalFilename(),
                uploadReqVO.getDirectory(), file.getContentType()));
    }

    @GetMapping("/presigned-url")
    @Operation(summary = "获取文件预签名地址（上传）", description = "模式二：前端上传文件：用于前端直接上传七牛、阿里云 OSS 等文件存储器")
    @Parameters({
            @Parameter(name = "name", description = "文件名称", required = true),
            @Parameter(name = "directory", description = "文件目录")
    })
    public CommonResult<FilePresignedUrlRespVO> getFilePresignedUrl(
            @RequestParam("name") String name,
            @RequestParam(value = "directory", required = false) String directory) {
        return success(fileService.presignPutUrl(name, directory));
    }

    @PostMapping("/create")
    @Operation(summary = "创建文件", description = "模式二：前端上传文件：配合 presigned-url 接口，记录上传了上传的文件")
    @PermitAll
    public CommonResult<Long> createFile(@Valid @RequestBody FileCreateReqVO createReqVO) {
        return success(fileService.createFile(createReqVO));
    }

}
