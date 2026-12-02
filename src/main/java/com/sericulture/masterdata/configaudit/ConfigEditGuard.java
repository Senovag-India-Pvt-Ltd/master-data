package com.sericulture.masterdata.configaudit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * SV-017: server-side role restriction for changing scheme rules and incentive / subsidy parameters.
 * An add / edit / delete call on one of the {@link #RULES} masters is allowed only when the caller's role (from the
 * JWT) holds that screen's menu permission in Role Config (rp_role_association to rp_page_permission.map_code), the
 * same permission that shows the screen in the menu. Otherwise the call is refused with 403 and the attempt is
 * written to scheme_config_audit as DENIED.
 * config-audit.enforce-role=false switches the check off; config-audit.always-allowed-role-ids lists roles that may
 * always edit.
 */
@Slf4j
@Component
public class ConfigEditGuard implements HandlerInterceptor {

    public static final String DENIED = "DENIED";
    public static final String DENIED_CODE = "CONFIG_EDIT_DENIED";

    public record Rule(String prefix, String configName, String entityName, String permission, String idKey) {
    }

    /** Controller base path, screen name, entity, menu permission, id field of the edit request body. */
    public static final List<Rule> RULES = List.of(
            new Rule("/v1/scSubSchemeDetails/", "Component Type (Sub Scheme Details)", "ScSubSchemeDetails", "Admin_Master_Service_Sub_Scheme_Details", "scSubSchemeDetailsId"),
            new Rule("/v1/scComponent/", "Component", "ScComponent", "Admin_Master_Service_Component", "scComponentId"),
            new Rule("/v1/scUnitCost/", "Unit Cost", "ScUnitCost", "Admin_Master_Service_Unit_Cost", "scUnitCostId"),
            new Rule("/v1/schemeQuota/", "Scheme Quota", "SchemeQuota", "Admin_Master_Service_Scheme_Quota", "schemeQuotaId"),
            new Rule("/v1/configureSilkIncentive/", "Configure Silk Incentive", "ConfigureSilkIncentive", "Admin_Master_Service_Calculation_SILK", "silkIncentiveId"),
            new Rule("/v1/configureIcb/", "Configure ICB", "ConfigureIcb", "Admin_Master_Service_Calculation_Icb", "icbId"),
            new Rule("/v1/configureImcb/", "Configure IMCB/MERM", "ConfigureImcb", "Admin_Master_Service_Calculation_Imcb", "imcbId"),
            new Rule("/v1/configureAdoptingBoiler/", "Configure Adopting Boiler", "ConfigureAdoptingBoiler", "Admin_Master_Service_Calculation_Adopting", "adoptingBoilerId"),
            new Rule("/v1/configureReelingShed/", "Configure Reeling Shed / Generator / Solar", "ConfigureReelingShed", "Admin_Master_Service_Calculation_reeling", "reelingShedId"),
            new Rule("/v1/configurePmkysAmount/", "Configure PMKSY Amount", "ConfigurePmkysAmount", "Admin_Master_Service_Calculation_PMKSY", "configurePmkysAmountId"),
            new Rule("/v1/armCalculation/", "ARM Calculation", "ArmCalculation", "Admin_Master_Service_Calculation_ARM", "armCalculationId"));

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern WRITE = Pattern.compile("^(add|edit|update-group-settings|delete/([^/]+))/?$");

    static final String HAS_PERMISSION = "SELECT COUNT(1) FROM dbo.rp_role_association a "
            + "JOIN dbo.rp_page_permission p ON CAST(a.value AS VARCHAR(20)) = CAST(p.rp_page_permission_id AS VARCHAR(20)) "
            + "WHERE a.role_id = ? AND a.active = 1 AND p.active = 1 AND p.map_code = ?";

    private final ObjectProvider<JdbcTemplate> jdbc;
    private final ConfigAuditWriter writer;
    private final boolean enforce;
    private final Set<Long> alwaysAllowed;

    public ConfigEditGuard(ObjectProvider<JdbcTemplate> jdbc, ConfigAuditWriter writer,
                           @Value("${config-audit.enforce-role:true}") boolean enforce,
                           @Value("${config-audit.always-allowed-role-ids:}") String alwaysAllowed) {
        this.jdbc = jdbc;
        this.writer = writer;
        this.enforce = enforce;
        this.alwaysAllowed = Arrays.stream(alwaysAllowed.split(","))
                .map(String::trim).filter(s -> s.matches("\\d+")).map(Long::valueOf).collect(Collectors.toSet());
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!enforce || "GET".equals(request.getMethod()) || "OPTIONS".equals(request.getMethod())) return true;
        String path = request.getRequestURI().substring(request.getContextPath().length());
        for (Rule rule : RULES) {
            if (!path.startsWith(rule.prefix())) continue;
            Matcher m = WRITE.matcher(path.substring(rule.prefix().length()));
            if (!m.matches()) return true;
            ConfigAuditUser user = ConfigAuditUser.current();
            if (hasPermission(user.roleId(), rule.permission())) return true;
            String recordId = m.group(2) != null ? m.group(2) : idFromBody(request, rule.idKey());
            writer.write(List.of(new ConfigAuditWriter.Row(rule.configName(), rule.permission(), rule.entityName(),
                    recordId, DENIED, null, null, null, request.getRequestURI())));
            log.warn("SV-017 denied {} {} for user {} role {}", request.getMethod(), path, user.username(), user.roleId());
            deny(response, rule.configName());
            return false;
        }
        return true;
    }

    public boolean hasPermission(Long roleId, String permission) {
        if (roleId == null) return false;
        if (alwaysAllowed.contains(roleId)) return true;
        Integer n = jdbc.getObject().queryForObject(HAS_PERMISSION, Integer.class, roleId, permission);
        return n != null && n > 0;
    }

    /** The request is refused, so its body is not needed downstream and can be read here. */
    private static String idFromBody(HttpServletRequest request, String idKey) {
        try {
            JsonNode node = JSON.readTree(request.getInputStream());
            JsonNode id = node == null ? null : node.get(idKey);
            return id == null || id.isNull() ? null : id.asText();
        } catch (Exception e) {
            return null;
        }
    }

    private static void deny(HttpServletResponse response, String configName) throws java.io.IOException {
        String msg = "Your role is not permitted to change " + configName
                + ". Ask the administrator to grant this screen in Role Config.";
        String json = "{\"content\":null,\"errorCode\":\"" + DENIED_CODE + "\","
                + "\"errorMessages\":[{\"errorType\":\"VALIDATION\",\"message\":[{\"message\":\"" + msg + "\"}]}],"
                + "\"validationErrors\":{}}";
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(json);
    }
}
