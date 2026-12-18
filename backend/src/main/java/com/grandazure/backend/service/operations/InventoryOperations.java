package com.grandazure.backend.service.operations;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.ReservationService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

final class InventoryOperations extends OperationsSupport {
    InventoryOperations(JdbcTemplate db, AuthService auth, ReservationService reservations) {
        super(db, auth, reservations);
    }

    List<Map<String, Object>> inventory(int limit, int offset) {
        return db.queryForList("SELECT *,CASE WHEN stock=0 THEN 'OUT_OF_STOCK' WHEN stock<=reorder_level THEN 'LOW_STOCK' ELSE 'IN_STOCK' END AS status FROM ga_inventory ORDER BY id LIMIT ? OFFSET ?", limit, offset);
    }

    List<Map<String, Object>> movements(int limit, int offset) {
        return db.queryForList("SELECT m.id,i.sku,i.name,m.delta,m.reason,m.actor_id,m.created_at FROM ga_stock_movements m JOIN ga_inventory i ON i.id=m.item_id ORDER BY m.id DESC LIMIT ? OFFSET ?", limit, offset);
    }

    void inventorySave(Map<String, String> p, long actor) {
        String sku = text(p, "sku", 40), name = text(p, "name", 120), cat = text(p, "category", 60), unit = text(p, "unit", 30);
        int reorder = integer(p, "reorderLevel", 0, 1000000);
        long id;
        if (optional(p, "id", 20).isEmpty()) id = db.queryForObject("INSERT INTO ga_inventory(sku,name,category,unit,reorder_level) VALUES (?,?,?,?,?) RETURNING id", Long.class, sku, name, cat, unit, reorder);
        else {
            id = id(p, "id");
            if (db.update("UPDATE ga_inventory SET sku=?,name=?,category=?,unit=?,reorder_level=? WHERE id=?", sku, name, cat, unit, reorder, id) != 1) throw error(HttpStatus.NOT_FOUND, "Item not found");
        }
        event(actor, "INVENTORY_SAVED", "INVENTORY", id);
    }

    void stock(Map<String, String> p, long actor) {
        long id = id(p, "itemId");
        int delta = integer(p, "delta", -1000000, 1000000);
        var row = one("SELECT stock FROM ga_inventory WHERE id=? FOR UPDATE", id);
        long next = ((Number) row.get("stock")).longValue() + delta;
        if (delta == 0 || next<0 || next> 100000000) throw conflict("Invalid resulting stock");
        db.update("INSERT INTO ga_stock_movements(item_id,delta,reason,request_id,actor_id) VALUES (?,?,?,?,?)", id, delta, text(p, "reason", 240), requestId(p), actor);
        db.update("UPDATE ga_inventory SET stock=? WHERE id=?", next, id);
        event(actor, "STOCK_MOVED", "INVENTORY", id);
    }
}
