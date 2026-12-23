package com.grandazure.backend.service.operations;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.ReservationService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;

public final class OperationsEngine extends OperationsSupport {
    private final BillingOperations billingOperations;

    private final InventoryOperations inventoryOperations;

    private final RoomTaskOperations roomTaskOperations;

    private final AllocationOperations allocationOperations;

    private final PricingOperations pricingOperations;

    private final ReportingOperations reportingOperations;

    private final HotelSettingsOperations hotelSettingsOperations;

    public OperationsEngine(JdbcTemplate db, AuthService auth, ReservationService reservations) {
        super(db, auth, reservations);
        billingOperations = new BillingOperations(db, auth, reservations);
        inventoryOperations = new InventoryOperations(db, auth, reservations);
        roomTaskOperations = new RoomTaskOperations(db, auth, reservations);
        allocationOperations = new AllocationOperations(db, auth, reservations);
        pricingOperations = new PricingOperations(db, auth, reservations);
        reportingOperations = new ReportingOperations(db, auth, reservations, billingOperations);
        hotelSettingsOperations = new HotelSettingsOperations(db, auth, reservations);
    }

    public List<Map<String, Object>> read(String subject, String view, Map<String, String> p) {
        actor(subject, Set.of("pricing", "rules", "settings", "analytics", "closing", "audit").contains(view));
        int limit = p.containsKey("limit") ? integer(p, "limit", 1, 100) : 50, offset = p.containsKey("offset") ? integer(p, "offset", 0, 10_000_000) : 0;
        return switch (view) {
            case "folios" -> billingOperations.folios(p, limit, offset);
            case "folios-count" -> billingOperations.foliosCount(p);
            case "bill" -> billingOperations.bill(p);
            case "payments" -> billingOperations.payments(p);
            case "catalog" -> billingOperations.catalog(limit, offset);
            case "inventory" -> inventoryOperations.inventory(limit, offset);
            case "movements" -> inventoryOperations.movements(limit, offset);
            case "tasks" -> roomTaskOperations.tasks(p, limit, offset);
            case "floor" -> roomTaskOperations.floor(p, limit, offset);
            case "calendar" -> roomTaskOperations.calendar(p, limit, offset);
            case "allocation" -> allocationOperations.allocation(p, limit, offset);
            case "pricing" -> pricingOperations.pricing(p, limit, offset);
            case "rules" -> pricingOperations.rules(limit, offset);
            case "settings" -> hotelSettingsOperations.settings();
            case "analytics" -> reportingOperations.analytics(p);
            case "closing" -> reportingOperations.closing(limit, offset);
            case "audit" -> reportingOperations.audit(limit, offset);
            default -> throw error(HttpStatus.NOT_FOUND, "Unknown view");
        };
    }

    public Map<String, Object> write(String subject, String action, Map<String, String> p) {
        var who = actor(subject, Set.of("service-save", "discount", "refund", "rule-save", "price-apply", "settings-save", "close-day", "inventory-save", "room-hold", "room-release").contains(action));
        long actor = actorId(who);
        if (p == null) throw bad("Missing request");
        try {
            switch (action) {
                case "open-folio" -> billingOperations.openFolio(p, actor);
                case "charge" -> billingOperations.charge(p, actor);
                case "payment" -> billingOperations.payment(p, actor);
                case "discount" -> billingOperations.discount(p, actor);
                case "refund" -> billingOperations.refund(p, actor);
                case "finalize" -> billingOperations.finalizeInvoice(p, actor);
                case "service-save" -> billingOperations.serviceSave(p, actor);
                case "inventory-save" -> inventoryOperations.inventorySave(p, actor);
                case "stock" -> inventoryOperations.stock(p, actor);
                case "task-create" -> roomTaskOperations.taskCreate(p, actor);
                case "task-update" -> roomTaskOperations.taskUpdate(p, actor);
                case "room-ready" -> roomTaskOperations.roomReady(subject, p);
                case "room-hold", "room-release" -> roomTaskOperations.roomHold(subject, action, p, actor);
                case "rule-save" -> pricingOperations.ruleSave(p, actor);
                case "price-apply" -> pricingOperations.priceApply(p, actor);
                case "settings-save" -> hotelSettingsOperations.settingsSave(p, actor);
                case "close-day" -> reportingOperations.closeDay(p, actor);
                default -> throw error(HttpStatus.NOT_FOUND, "Unknown operation");
            }
        } catch (DataIntegrityViolationException e) {
            throw conflict("Duplicate or conflicting record. Refresh before retrying.");
        }
        // Tells the screen when money counts towards the next day because today is already closed.
        return Set.of("payment", "refund", "finalize").contains(action)
                ? Map.of("saved", true, "businessDate", billingOperations.businessDay().toString()) : Map.of("saved", true);
    }

    public Map<String, Object> invoicePdf(String subject, long bookingId) {
        return billingOperations.invoicePdf(subject, bookingId);
    }
}
