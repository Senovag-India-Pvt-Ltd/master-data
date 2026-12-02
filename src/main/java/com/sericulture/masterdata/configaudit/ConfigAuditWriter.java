package com.sericulture.masterdata.configaudit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.util.List;

/**
 * SV-017: writes rows to scheme_config_audit (db-scripts/ddl/V009__scheme_config_audit.sql).
 * JdbcTemplate joins the surrounding JPA transaction, so an audit row is committed or rolled back together with the
 * change it describes. Rejected attempts (no transaction) are committed on their own.
 */
@Slf4j
@Component
public class ConfigAuditWriter {

    public static final String SOURCE = "master-data";

    static final String INSERT = "INSERT INTO dbo.scheme_config_audit "
            + "(config_name, permission_code, entity_name, record_id, action, field_name, old_value, new_value, "
            + " changed_by, user_master_id, role_id, request_path, source_service, changed_date) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private final ObjectProvider<JdbcTemplate> jdbc;

    public ConfigAuditWriter(ObjectProvider<JdbcTemplate> jdbc) {
        this.jdbc = jdbc;
    }

    public record Row(String configName, String permissionCode, String entityName, String recordId, String action,
                      String fieldName, String oldValue, String newValue, String requestPath) {
    }

    public void write(List<Row> rows) {
        if (rows.isEmpty()) return;
        ConfigAuditUser user = ConfigAuditUser.current();
        Timestamp now = new Timestamp(System.currentTimeMillis());
        try {
            jdbc.getObject().batchUpdate(INSERT, rows, rows.size(), (ps, r) -> {
                ps.setString(1, r.configName());
                ps.setString(2, r.permissionCode());
                ps.setString(3, r.entityName());
                ps.setString(4, r.recordId());
                ps.setString(5, r.action());
                ps.setString(6, r.fieldName());
                ps.setString(7, r.oldValue());
                ps.setString(8, r.newValue());
                ps.setString(9, user.username());
                ps.setObject(10, user.userMasterId());
                ps.setObject(11, user.roleId());
                ps.setString(12, r.requestPath());
                ps.setString(13, SOURCE);
                ps.setTimestamp(14, now);
            });
        } catch (RuntimeException e) {
            // A missing audit table must not block master maintenance; the log line keeps the evidence.
            log.error("SV-017 scheme_config_audit write failed for {} row(s): {} | rows={}", rows.size(), e.getMessage(), rows);
        }
    }
}
