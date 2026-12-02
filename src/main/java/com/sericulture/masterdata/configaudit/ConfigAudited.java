package com.sericulture.masterdata.configaudit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * SV-017: marks a scheme-rule / incentive-parameter entity whose every add, edit and delete is written, field by
 * field with old and new values, to scheme_config_audit by {@link ConfigAuditInterceptor}.
 * {@link #value()} is the screen name shown in the Scheme Config Audit Log; {@link #permission()} is the menu
 * permission (rp_page_permission.map_code) of that screen, which also decides who may change it and see its history.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ConfigAudited {
    String value();

    String permission();
}
