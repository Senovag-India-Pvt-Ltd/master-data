package com.sericulture.masterdata.configaudit;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigAuditInterceptorTest {

    @ConfigAudited(value = "Unit Cost", permission = "Admin_Master_Service_Unit_Cost")
    static class Audited {
    }

    static class NotAudited {
    }

    /** Captures rows instead of writing them. */
    static class CapturingWriter extends ConfigAuditWriter {
        final List<Row> rows = new ArrayList<>();

        CapturingWriter() {
            super(null);
        }

        @Override
        public void write(List<Row> r) {
            rows.addAll(r);
        }
    }

    private static final String[] NAMES = {"centralShare", "stateShare", "active", "modifiedBy", "modifiedDate"};

    @Test
    void editRecordsOnlyChangedFieldsWithOldAndNewValues() {
        CapturingWriter w = new CapturingWriter();
        ConfigAuditInterceptor i = new ConfigAuditInterceptor(w);
        Object[] before = {new BigDecimal("50.00"), new BigDecimal("40"), true, "a", null};
        Object[] after = {new BigDecimal("50"), new BigDecimal("45.5"), true, "b", null};

        i.onFlushDirty(new Audited(), (Object) 7L, after, before, NAMES, null);
        i.postFlush(Collections.emptyIterator());

        assertEquals(1, w.rows.size());
        ConfigAuditWriter.Row r = w.rows.get(0);
        assertEquals("EDIT", r.action());
        assertEquals("stateShare", r.fieldName());
        assertEquals("40", r.oldValue());
        assertEquals("45.5", r.newValue());
        assertEquals("7", r.recordId());
        assertEquals("Audited", r.entityName());
        assertEquals("Unit Cost", r.configName());
        assertEquals("Admin_Master_Service_Unit_Cost", r.permissionCode());
    }

    @Test
    void softDeleteIsRecordedAsDelete() {
        CapturingWriter w = new CapturingWriter();
        ConfigAuditInterceptor i = new ConfigAuditInterceptor(w);
        i.onFlushDirty(new Audited(), (Object) 3L, new Object[]{1, 2, false, "x", null},
                new Object[]{1, 2, true, "x", null}, NAMES, null);
        i.postFlush(Collections.emptyIterator());
        assertEquals(1, w.rows.size());
        assertEquals("DELETE", w.rows.get(0).action());
    }

    @Test
    void addRecordsNonBlankFieldsAndSkipsUnauditedEntities() {
        CapturingWriter w = new CapturingWriter();
        ConfigAuditInterceptor i = new ConfigAuditInterceptor(w);
        i.onSave(new Audited(), (Object) 9L, new Object[]{new BigDecimal("60"), null, true, "u", null}, NAMES, null);
        i.onSave(new NotAudited(), (Object) 10L, new Object[]{1, 2, true, "u", null}, NAMES, null);
        i.postFlush(Collections.emptyIterator());
        assertEquals(1, w.rows.size());
        assertEquals("ADD", w.rows.get(0).action());
        assertEquals("centralShare", w.rows.get(0).fieldName());
        assertEquals("60", w.rows.get(0).newValue());
    }

    @Test
    void sameTreatsBlankAndNumericScaleAsEqual() {
        assertTrue(ConfigAuditInterceptor.same(null, ""));
        assertTrue(ConfigAuditInterceptor.same(new BigDecimal("1.0"), new BigDecimal("1")));
        assertTrue(ConfigAuditInterceptor.same(1.5f, 1.5d));
        assertFalse(ConfigAuditInterceptor.same("a", "b"));
        assertEquals("12.5", ConfigAuditInterceptor.format(12.50f));
    }
}
