package com.sericulture.masterdata.configaudit;

import com.sericulture.masterdata.model.ResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import lombok.Data;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * SV-017: read side of the scheme-config audit trail (scheme_config_audit, written by master-data and dbt).
 * search / config-names need the "Scheme Config Audit Log" menu permission; history of one record is also open to
 * roles that may edit that screen.
 */
@RestController
@RequestMapping("/v1/config-audit")
public class ConfigAuditController {

    public static final String AUDIT_PERMISSION = "Admin_Master_Service_Config_Audit";
    /** Screens audited by the dbt service (see dbt configaudit.ConfigEditGuard). */
    private static final List<String> DBT_CONFIG_NAMES = List.of("Configure Bonus Amount", "Configure RH Amount");
    private static final String COLUMNS = "scheme_config_audit_id AS id, config_name AS configName, "
            + "entity_name AS entityName, record_id AS recordId, action, field_name AS fieldName, "
            + "old_value AS oldValue, new_value AS newValue, changed_by AS changedBy, role_id AS roleId, "
            + "(SELECT TOP 1 r.role_name FROM dbo.role_master r WHERE r.role_id = a.role_id) AS roleName, "
            + "request_path AS requestPath, source_service AS sourceService, changed_date AS changedDate";

    private final JdbcTemplate jdbc;
    private final ConfigEditGuard guard;

    public ConfigAuditController(JdbcTemplate jdbc, ConfigEditGuard guard) {
        this.jdbc = jdbc;
        this.guard = guard;
    }

    @Data
    public static class SearchRequest {
        private String configName;
        private String entityName;
        private String recordId;
        private String changedBy;
        private String action;
        private String fromDate;
        private String toDate;
        private Integer pageNumber;
        private Integer pageSize;
    }

    @Operation(summary = "SV-017: search the scheme rule / parameter change log")
    @PostMapping("/search")
    public ResponseEntity<?> search(@RequestBody SearchRequest req) {
        ResponseWrapper rw = ResponseWrapper.createWrapper(Map.class);
        if (!guard.hasPermission(ConfigAuditUser.current().roleId(), AUDIT_PERMISSION)) {
            rw.setContent(error("Your role does not have the Scheme Config Audit Log permission."));
            return ResponseEntity.ok(rw);
        }
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        eq(where, args, "config_name", req.getConfigName());
        eq(where, args, "entity_name", req.getEntityName());
        eq(where, args, "record_id", req.getRecordId());
        eq(where, args, "action", req.getAction());
        if (notBlank(req.getChangedBy())) {
            where.append(" AND changed_by LIKE ?");
            args.add("%" + req.getChangedBy().trim() + "%");
        }
        LocalDate from = date(req.getFromDate());
        LocalDate to = date(req.getToDate());
        if (from != null) {
            where.append(" AND changed_date >= ?");
            args.add(java.sql.Date.valueOf(from));
        }
        if (to != null) {
            where.append(" AND changed_date < ?");
            args.add(java.sql.Date.valueOf(to.plusDays(1)));
        }
        int size = req.getPageSize() == null || req.getPageSize() < 1 ? 50 : Math.min(req.getPageSize(), 5000);
        int page = req.getPageNumber() == null || req.getPageNumber() < 0 ? 0 : req.getPageNumber();

        Long total = jdbc.queryForObject("SELECT COUNT(1) FROM dbo.scheme_config_audit" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(page * size);
        pageArgs.add(size);
        List<Map<String, Object>> items = jdbc.queryForList("SELECT " + COLUMNS + " FROM dbo.scheme_config_audit a" + where
                + " ORDER BY changed_date DESC, scheme_config_audit_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                pageArgs.toArray());

        Map<String, Object> content = new HashMap<>();
        content.put("items", items);
        content.put("totalItems", total == null ? 0 : total);
        content.put("totalPages", total == null ? 0 : (total + size - 1) / size);
        content.put("currentPage", page);
        rw.setContent(content);
        return ResponseEntity.ok(rw);
    }

    @Operation(summary = "SV-017: screens that have audit entries")
    @GetMapping("/config-names")
    public ResponseEntity<?> configNames() {
        ResponseWrapper rw = ResponseWrapper.createWrapper(Map.class);
        if (!guard.hasPermission(ConfigAuditUser.current().roleId(), AUDIT_PERMISSION)) {
            rw.setContent(error("Your role does not have the Scheme Config Audit Log permission."));
            return ResponseEntity.ok(rw);
        }
        List<String> fromLog = jdbc.queryForList(
                "SELECT DISTINCT config_name FROM dbo.scheme_config_audit WHERE config_name IS NOT NULL", String.class);
        java.util.TreeSet<String> names = new java.util.TreeSet<>(fromLog);
        ConfigEditGuard.RULES.forEach(r -> names.add(r.configName()));
        names.addAll(DBT_CONFIG_NAMES);
        Map<String, Object> content = new HashMap<>();
        content.put("configNames", new ArrayList<>(names));
        rw.setContent(content);
        return ResponseEntity.ok(rw);
    }

    @Data
    public static class HistoryRequest {
        private String entityName;
        private String recordId;
    }

    @Operation(summary = "SV-017: change history of one scheme rule / parameter record")
    @PostMapping("/history")
    public ResponseEntity<?> history(@RequestBody HistoryRequest req) {
        ResponseWrapper rw = ResponseWrapper.createWrapper(Map.class);
        if (!notBlank(req.getEntityName()) || !notBlank(req.getRecordId())) {
            rw.setContent(error("entityName and recordId are required."));
            return ResponseEntity.ok(rw);
        }
        Long roleId = ConfigAuditUser.current().roleId();
        List<Map<String, Object>> items = jdbc.queryForList("SELECT " + COLUMNS + ", permission_code AS permissionCode"
                + " FROM dbo.scheme_config_audit a WHERE entity_name = ? AND record_id = ?"
                + " ORDER BY changed_date DESC, scheme_config_audit_id DESC", req.getEntityName(), req.getRecordId().trim());
        String screenPermission = ConfigEditGuard.RULES.stream()
                .filter(r -> r.entityName().equals(req.getEntityName())).map(ConfigEditGuard.Rule::permission)
                .findFirst()
                .orElse(items.isEmpty() ? null : (String) items.get(0).get("permissionCode"));
        boolean allowed = guard.hasPermission(roleId, AUDIT_PERMISSION)
                || (screenPermission != null && guard.hasPermission(roleId, screenPermission));
        if (!allowed) {
            rw.setContent(error("Your role may not view the change history of this screen."));
            return ResponseEntity.ok(rw);
        }
        items.forEach(m -> m.remove("permissionCode"));
        Map<String, Object> content = new HashMap<>();
        content.put("items", items);
        content.put("totalItems", items.size());
        rw.setContent(content);
        return ResponseEntity.ok(rw);
    }

    private static Map<String, Object> error(String description) {
        Map<String, Object> m = new HashMap<>();
        m.put("error", true);
        m.put("error_description", description);
        return m;
    }

    private static void eq(StringBuilder where, List<Object> args, String column, String value) {
        if (notBlank(value)) {
            where.append(" AND ").append(column).append(" = ?");
            args.add(value.trim());
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static LocalDate date(String s) {
        if (!notBlank(s)) return null;
        try {
            return LocalDate.parse(s.trim().substring(0, Math.min(10, s.trim().length())));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
