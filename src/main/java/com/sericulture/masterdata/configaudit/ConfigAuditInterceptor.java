package com.sericulture.masterdata.configaudit;

import jakarta.servlet.http.HttpServletRequest;
import org.hibernate.Interceptor;
import org.hibernate.Transaction;
import org.hibernate.type.Type;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * SV-017: Hibernate interceptor that records every add / edit / delete of an entity marked {@link ConfigAudited}:
 * one scheme_config_audit row per changed field with the old and new value, who made the change, their role and
 * when. Hibernate hands over the state as loaded from the database and the state being written, so the trail is
 * complete whichever service method performs the save. A soft delete (active true to false) is recorded as DELETE.
 * Rows are collected during the flush and written in {@link #postFlush}, inside the same transaction.
 */
public class ConfigAuditInterceptor implements Interceptor {

    public static final String ADD = "ADD";
    public static final String EDIT = "EDIT";
    public static final String DELETE = "DELETE";

    private static final Set<String> SKIPPED = Set.of("createdBy", "modifiedBy", "createdDate", "modifiedDate");

    private final ConfigAuditWriter writer;
    private final ThreadLocal<List<ConfigAuditWriter.Row>> pending = ThreadLocal.withInitial(ArrayList::new);

    public ConfigAuditInterceptor(ConfigAuditWriter writer) {
        this.writer = writer;
    }

    @Override
    public boolean onSave(Object entity, Object id, Object[] state, String[] propertyNames, Type[] types) {
        ConfigAudited audited = audited(entity);
        if (audited == null) return false;
        String path = requestPath();
        for (int i = 0; i < propertyNames.length; i++) {
            String p = propertyNames[i];
            if (SKIPPED.contains(p) || "active".equals(p) || isBlank(state[i])) continue;
            queue(audited, entity, id, ADD, p, null, format(state[i]), path);
        }
        return false;
    }

    @Override
    public boolean onFlushDirty(Object entity, Object id, Object[] currentState, Object[] previousState,
                                String[] propertyNames, Type[] types) {
        ConfigAudited audited = audited(entity);
        if (audited == null || previousState == null) return false;
        String path = requestPath();
        int activeIdx = indexOf(propertyNames, "active");
        if (activeIdx >= 0 && Boolean.TRUE.equals(previousState[activeIdx])
                && Boolean.FALSE.equals(currentState[activeIdx])) {
            queue(audited, entity, id, DELETE, "active", "true", "false", path);
            return false;
        }
        for (int i = 0; i < propertyNames.length; i++) {
            String p = propertyNames[i];
            if (SKIPPED.contains(p) || same(previousState[i], currentState[i])) continue;
            queue(audited, entity, id, EDIT, p, format(previousState[i]), format(currentState[i]), path);
        }
        return false;
    }

    @Override
    public void onDelete(Object entity, Object id, Object[] state, String[] propertyNames, Type[] types) {
        ConfigAudited audited = audited(entity);
        if (audited == null) return;
        String path = requestPath();
        for (int i = 0; i < propertyNames.length; i++) {
            String p = propertyNames[i];
            if (SKIPPED.contains(p) || isBlank(state[i])) continue;
            queue(audited, entity, id, DELETE, p, format(state[i]), null, path);
        }
    }

    @Override
    public void postFlush(Iterator<Object> entities) {
        List<ConfigAuditWriter.Row> rows = pending.get();
        if (rows.isEmpty()) return;
        List<ConfigAuditWriter.Row> copy = new ArrayList<>(rows);
        rows.clear();
        writer.write(copy);
    }

    @Override
    public void afterTransactionCompletion(Transaction tx) {
        pending.remove();
    }

    private void queue(ConfigAudited audited, Object entity, Object id, String action, String field,
                       String oldValue, String newValue, String path) {
        pending.get().add(new ConfigAuditWriter.Row(audited.value(), audited.permission(),
                entity.getClass().getSimpleName(), id == null ? null : String.valueOf(id), action, field,
                oldValue, newValue, path));
    }

    private static ConfigAudited audited(Object entity) {
        return entity == null ? null : entity.getClass().getAnnotation(ConfigAudited.class);
    }

    private static int indexOf(String[] names, String name) {
        for (int i = 0; i < names.length; i++) if (name.equals(names[i])) return i;
        return -1;
    }

    private static boolean isBlank(Object v) {
        return v == null || (v instanceof String s && s.isBlank());
    }

    static boolean same(Object a, Object b) {
        if (isBlank(a) && isBlank(b)) return true;
        if (a == null || b == null) return false;
        if (a instanceof BigDecimal x && b instanceof BigDecimal y) return x.compareTo(y) == 0;
        if (a instanceof Number x && b instanceof Number y) return Double.compare(x.doubleValue(), y.doubleValue()) == 0;
        if (a instanceof Date x && b instanceof Date y) return x.getTime() == y.getTime();
        return Objects.equals(a, b);
    }

    static String format(Object v) {
        if (v == null) return null;
        if (v instanceof BigDecimal b) return b.stripTrailingZeros().toPlainString();
        if (v instanceof Float || v instanceof Double) {
            double d = ((Number) v).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) return v.toString();
            return new BigDecimal(v.toString()).stripTrailingZeros().toPlainString();
        }
        if (v instanceof Date d) {
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            boolean midnight = c.get(Calendar.HOUR_OF_DAY) == 0 && c.get(Calendar.MINUTE) == 0 && c.get(Calendar.SECOND) == 0;
            return new SimpleDateFormat(midnight ? "yyyy-MM-dd" : "yyyy-MM-dd HH:mm:ss").format(d);
        }
        String s = String.valueOf(v);
        return s.length() > 4000 ? s.substring(0, 4000) : s;
    }

    private static String requestPath() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a) {
            HttpServletRequest r = a.getRequest();
            return r.getRequestURI();
        }
        return null;
    }
}
