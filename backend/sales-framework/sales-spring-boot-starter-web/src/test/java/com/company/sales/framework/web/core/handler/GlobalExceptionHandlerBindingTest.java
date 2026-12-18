package com.company.sales.framework.web.core.handler;

import com.company.sales.framework.common.pojo.CommonResult;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * F-17：GET 分页 / 表单的 @ModelAttribute 绑定失败抛的是 MethodArgumentNotValidException（BindException 子类），
 * 处理结果里不能再出现 java.lang.* 这类内部类型名。
 */
public class GlobalExceptionHandlerBindingTest {

    // 这两个用例只覆盖参数校验处理器，不碰 apiErrorLogApi，传 null 即可
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler("test", null);

    /** 造一个真实 MethodParameter（MethodArgumentNotValidException 需要它，否则 getBindingResult 会 NPE） */
    private static MethodParameter dummyParameter() throws NoSuchMethodException {
        return new MethodParameter(
                GlobalExceptionHandlerBindingTest.class.getDeclaredMethod("dummy", Object.class), 0);
    }

    @SuppressWarnings("unused")
    private void dummy(Object arg) {
        // 仅用于提供 MethodParameter
    }

    private static BeanPropertyBindingResult bindingResult(FieldError error) {
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "pageReqVO");
        result.addError(error);
        return result;
    }

    @Test
    public void pageNoNotANumberDoesNotLeakJavaLang() throws Exception {
        // 模拟 /page?pageNo=abc 绑定到 Integer 的结果：默认 message 里带着 java.lang.String / java.lang.Integer
        String rawDefault = "Failed to convert property value of type 'java.lang.String' to required type "
                + "'java.lang.Integer' for property 'pageNo'; For input string: \"abc\"";
        FieldError bindingError = new FieldError("pageReqVO", "pageNo", "abc", true,
                new String[]{"typeMismatch"}, null, rawDefault);
        MethodArgumentNotValidException ex =
                new MethodArgumentNotValidException(dummyParameter(), bindingResult(bindingError));

        CommonResult<?> result = handler.methodArgumentNotValidExceptionExceptionHandler(ex);

        String msg = String.valueOf(result.getMsg());
        assertTrue(msg.contains("参数 pageNo 格式不对"), "应提示「参数 pageNo 格式不对」，实际：" + msg);
        assertFalse(msg.contains("java.lang"), "不能回显 java.lang.* 内部类型，实际：" + msg);
    }

    @Test
    public void businessValidationKeepsOriginalMessage() throws Exception {
        // 真正的业务校验（非绑定失败）仍保留原中文提示
        FieldError validationError = new FieldError("pageReqVO", "pageSize", 0, false,
                new String[]{"Min"}, null, "每页条数必须大于 0");
        MethodArgumentNotValidException ex =
                new MethodArgumentNotValidException(dummyParameter(), bindingResult(validationError));

        CommonResult<?> result = handler.methodArgumentNotValidExceptionExceptionHandler(ex);

        String msg = String.valueOf(result.getMsg());
        assertTrue(msg.contains("每页条数必须大于 0"), "业务校验应保留原提示，实际：" + msg);
    }
}
