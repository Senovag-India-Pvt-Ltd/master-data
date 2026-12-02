package com.sericulture.masterdata.configaudit;

import com.sericulture.authentication.model.JwtPayloadData;
import com.sericulture.authentication.service.UserInfoDetails;
import com.sericulture.authentication.utils.TokenDecrypterUtil;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** SV-017: the caller of the current request, read from the JWT (username, user_master id, role id). */
public record ConfigAuditUser(String username, Long userMasterId, Long roleId) {

    public static ConfigAuditUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return new ConfigAuditUser("SYSTEM", null, null);
        String name = auth.getName();
        try {
            if (auth.getPrincipal() instanceof UserInfoDetails details && details.getJwtToken() != null) {
                JwtPayloadData p = TokenDecrypterUtil.extractJwtPayload(details.getJwtToken());
                if (p != null) {
                    return new ConfigAuditUser(p.getUsername() != null ? p.getUsername() : name,
                            p.getUserMasterId(), p.getRoleId());
                }
            }
        } catch (RuntimeException ignored) {
            // an unreadable token still leaves the authenticated name
        }
        return new ConfigAuditUser(name, null, null);
    }
}
