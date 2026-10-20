package com.company.sales.framework.websocket.core.sender.local;

import com.company.sales.framework.websocket.core.sender.AbstractWebSocketMessageSender;
import com.company.sales.framework.websocket.core.sender.WebSocketMessageSender;
import com.company.sales.framework.websocket.core.session.WebSocketSessionManager;

/**
 * 本地的 {@link WebSocketMessageSender} 实现类
 *
 * 注意：仅仅适合单机场景！！！
 *
 * @author 渠道商机管理平台
 */
public class LocalWebSocketMessageSender extends AbstractWebSocketMessageSender {

    public LocalWebSocketMessageSender(WebSocketSessionManager sessionManager) {
        super(sessionManager);
    }

}
