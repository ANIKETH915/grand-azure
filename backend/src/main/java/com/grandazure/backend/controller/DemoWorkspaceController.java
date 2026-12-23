package com.grandazure.backend.controller;

import com.grandazure.backend.dto.ReservationData.*;
import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.DemoWorkspaceService;
import com.grandazure.backend.service.DemoWorkspaceService.DashboardSummary;
import com.grandazure.backend.service.DemoWorkspaceService.SampleRecords;
import com.grandazure.backend.service.StaffService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Demo hotel operations routed cleanly under /api/v1/demo and executed inside the authenticated workspace. */
@RestController
@Profile("postgres")
@RequestMapping("/api/v1/demo")
public class DemoWorkspaceController {
    private final DemoWorkspaceService workspace;

    public DemoWorkspaceController(DemoWorkspaceService workspace) {
        this.workspace = workspace;
    }

    private <T> ResponseEntity<T> ok(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(data);
    }

    private <T> ResponseEntity<T> created(T data) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(data);
    }

    @GetMapping("/auth/me")
    public ResponseEntity<AuthService.Identity> me(@AuthenticationPrincipal Jwt jwt) {
        return ok(workspace.identity(jwt));
    }

    @GetMapping("/samples")
    public ResponseEntity<SampleRecords> samples(@AuthenticationPrincipal Jwt jwt) {
        return ok(workspace.samples(jwt));
    }

    @GetMapping("/access/{area}")
    public ResponseEntity<Map<String, String>> access(@AuthenticationPrincipal Jwt jwt, @PathVariable String area) {
        return ok(workspace.access(jwt, area));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardSummary> dashboard(@AuthenticationPrincipal Jwt jwt) {
        return ok(workspace.dashboard(jwt));
    }

    @GetMapping("/audit")
    public ResponseEntity<List<StaffService.Audit>> audit(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(workspace.audit(jwt, limit, offset));
    }

    @GetMapping("/staff")
    public ResponseEntity<List<StaffService.Staff>> staff(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q, @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(workspace.staff(jwt, q, active, limit, offset));
    }

    @PostMapping("/staff")
    public ResponseEntity<StaffService.Staff> createStaff(@AuthenticationPrincipal Jwt jwt, @RequestBody StaffService.Create in) {
        return created(workspace.createStaff(jwt, in));
    }

    @PutMapping("/staff/{id}")
    public ResponseEntity<StaffService.Staff> editStaff(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody StaffService.Edit in) {
        return ok(workspace.editStaff(jwt, id, in));
    }

    @PutMapping("/staff/{id}/active")
    public ResponseEntity<StaffService.Staff> staffActive(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody StaffService.Active in) {
        return ok(workspace.staffActive(jwt, id, in));
    }

    @PostMapping("/staff/{id}/reset-password")
    public ResponseEntity<StaffService.Staff> resetStaff(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody StaffService.Reset in) {
        return ok(workspace.resetStaff(jwt, id, in));
    }

    @GetMapping("/rooms")
    public ResponseEntity<List<Room>> rooms(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(workspace.rooms(jwt, q, limit, offset));
    }

    @GetMapping("/rooms/available")
    public ResponseEntity<List<Room>> available(@AuthenticationPrincipal Jwt jwt, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut, @RequestParam(defaultValue = "1") int guests, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(workspace.available(jwt, checkIn, checkOut, guests, limit, offset));
    }

    @PostMapping("/rooms")
    public ResponseEntity<Room> createRoom(@AuthenticationPrincipal Jwt jwt, @RequestBody RoomInput in) {
        return created(workspace.createRoom(jwt, in));
    }

    @PutMapping("/rooms/{id}")
    public ResponseEntity<Room> updateRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody RoomInput in) {
        return ok(workspace.updateRoom(jwt, id, in));
    }

    @PutMapping("/rooms/{id}/status")
    public ResponseEntity<Room> roomStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody RoomState in) {
        return ok(workspace.changeRoomState(jwt, id, in));
    }

    @GetMapping("/guests")
    public ResponseEntity<List<Guest>> guests(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(workspace.guests(jwt, q, limit, offset));
    }

    @PostMapping("/guests")
    public ResponseEntity<Guest> createGuest(@AuthenticationPrincipal Jwt jwt, @RequestBody GuestInput in) {
        return created(workspace.createGuest(jwt, in));
    }

    @PutMapping("/guests/{id}")
    public ResponseEntity<Guest> updateGuest(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody GuestInput in) {
        return ok(workspace.updateGuest(jwt, id, in));
    }

    @GetMapping("/bookings")
    public ResponseEntity<List<Booking>> bookings(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long bookingId,
            @RequestParam(required = false) String roomNumber,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return ok(workspace.bookings(jwt, q, status, customerId, bookingId, roomNumber, year, from, to, checkIn, checkOut, limit, offset));
    }

    @GetMapping("/bookings/{id}")
    public ResponseEntity<Booking> booking(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ok(workspace.booking(jwt, id));
    }

    @PostMapping("/bookings")
    public ResponseEntity<Booking> reserve(@AuthenticationPrincipal Jwt jwt, @RequestBody BookingInput in) {
        return created(workspace.reserve(jwt, in));
    }

    @PutMapping("/bookings/{id}")
    public ResponseEntity<Booking> modifyBooking(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody BookingChange in) {
        return ok(workspace.modifyBooking(jwt, id, in));
    }

    @PostMapping("/bookings/{id}/cancel")
    public ResponseEntity<Booking> cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ok(workspace.cancelBooking(jwt, id));
    }

    @PostMapping("/bookings/{id}/check-in")
    public ResponseEntity<Booking> checkIn(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ok(workspace.checkIn(jwt, id));
    }

    @PostMapping("/bookings/{id}/check-out")
    public ResponseEntity<Booking> checkOut(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ok(workspace.checkOut(jwt, id));
    }

    @GetMapping("/operations/{view}")
    public ResponseEntity<List<Map<String, Object>>> read(@AuthenticationPrincipal Jwt jwt, @PathVariable String view, @RequestParam Map<String, String> params) {
        return ok(workspace.operationsRead(jwt, view, params).stream().map(OperationsController::normalize).toList());
    }

    @PostMapping("/operations/{action}")
    public ResponseEntity<Map<String, Object>> write(@AuthenticationPrincipal Jwt jwt, @PathVariable String action, @RequestBody Map<String, String> params) {
        return ok(workspace.operationsWrite(jwt, action, params));
    }

    @GetMapping("/operations/invoice/{id}")
    public ResponseEntity<Map<String, Object>> invoicePdf(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ok(workspace.invoicePdf(jwt, id));
    }
}
