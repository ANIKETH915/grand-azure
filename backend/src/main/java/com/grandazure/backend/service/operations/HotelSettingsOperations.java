package com.grandazure.backend.service.operations;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.ReservationService;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

final class HotelSettingsOperations extends OperationsSupport {
    HotelSettingsOperations(JdbcTemplate db, AuthService auth, ReservationService reservations) {
        super(db, auth, reservations);
    }

    List<Map<String, Object>> settings() {
        return db.queryForList("SELECT setting_key,setting_value FROM app_settings WHERE setting_key IN ('hotel_name','hotel_address','hotel_tax_id','room_tax_pct','check_in_time','check_out_time') ORDER BY setting_key");
    }

    void settingsSave(Map<String, String> p, long actor) {
        financialLock();
        putSetting("hotel_name", text(p, "hotelName", 120));
        putSetting("hotel_address", text(p, "hotelAddress", 255));
        putSetting("hotel_tax_id", optional(p, "taxId", 40));
        putSetting("room_tax_pct", tax(p, "roomTaxPct").toPlainString());
        for (String k : List.of("checkInTime", "checkOutTime")) {
            String s = text(p, k, 5);
            try {
                LocalTime.parse(s);
            } catch (Exception e) {
                throw bad("Invalid time");
            }
            putSetting(k.equals("checkInTime") ? "check_in_time" : "check_out_time", s);
        }
        event(actor, "HOTEL_SETTINGS_UPDATED", "SETTINGS", 0);
    }
}
