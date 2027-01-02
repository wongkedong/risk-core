package com.risk.platform.auth;

import com.risk.common.BizException;
import com.risk.common.ErrorCode;
import com.risk.common.RequestContext;
import com.risk.common.UserPrincipal;
import org.springframework.stereotype.Service;

/**
 * 统一管理员鉴权策略：仅 ADMIN 角色放行，越权抛 BizException(ErrorCode.FORBIDDEN) 映射 HTTP 403。
 */
@Service
public class AdminAccessPolicy {

    private static final String ROLE_ADMIN = "ADMIN";

    public void assertAdmin() {
        UserPrincipal user = RequestContext.get();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        if (!ROLE_ADMIN.equalsIgnoreCase(user.roleCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "权限不足，仅管理员可操作");
        }
    }
}
