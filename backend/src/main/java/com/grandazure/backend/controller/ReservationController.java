package com.grandazure.backend.controller;

import com.grandazure.backend.dto.ReservationData.*;
import com.grandazure.backend.service.HotelWorkspaces;
import com.grandazure.backend.service.ReservationService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("postgres")
@RequestMapping("/api/v1")
public class ReservationController {
    private final ReservationService reservations;
    private final HotelWorkspaces hotels;
    public ReservationController(ReservationService reservations, HotelWorkspaces hotels) {
        this.hotels = hotels;
        this.reservations = reservations;
    }
    private <T> ResponseEntity<T> ok(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(data);
    }
    private <T> ResponseEntity<T> created(T data) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(data);
    }
    @GetMapping("/rooms") public ResponseEntity<List<Room>> rooms(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(hotels.run(jwt, who -> reservations.rooms(who, q, limit, offset)));
    }
    @GetMapping("/rooms/available") public ResponseEntity<List<Room>> available(@AuthenticationPrincipal Jwt jwt, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut, @RequestParam(defaultValue = "1") int guests, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(hotels.run(jwt, who -> reservations.available(who, checkIn, checkOut, guests, limit, offset)));
    }
    @PostMapping("/rooms") public ResponseEntity<Room> createRoom(@AuthenticationPrincipal Jwt jwt, @RequestBody RoomInput in) {
        return created(hotels.run(jwt, who -> reservations.createRoom(who, in)));
    }
    @PutMapping("/rooms/{id}") public ResponseEntity<Room> updateRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody RoomInput in) {
        return ok(hotels.run(jwt, who -> reservations.updateRoom(who, id, in)));
    }
    @PutMapping("/rooms/{id}/status") public ResponseEntity<Room> status(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody RoomState in) {
        return ok(hotels.run(jwt, who -> reservations.changeRoomState(who, id, in)));
    }
    @GetMapping("/guests") public ResponseEntity<List<Guest>> guests(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String q, @RequestParam(defaultValue = "50") int limit, @RequestParam(defaultValue = "0") int offset) {
        return ok(hotels.run(jwt, who -> reservations.guests(who, q, limit, offset)));
    }
    @PostMapping("/guests") public ResponseEntity<Guest> guest(@AuthenticationPrincipal Jwt jwt, @RequestBody GuestInput in) {
        return created(hotels.run(jwt, who -> reservations.createGuest(who, in)));
    }
    @PutMapping("/guests/{id}") public ResponseEntity<Guest> updateGuest(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody GuestInput in) {
        return ok(hotels.run(jwt, who -> reservations.updateGuest(who, id, in)));
    }
    @GetMapping("/bookings") public ResponseEntity<List<Booking>> bookings(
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
        return ok(hotels.run(jwt, who -> reservations.bookings(who, q, status, customerId, bookingId, roomNumber, year, from, to, checkIn, checkOut, limit, offset)));
    }
    @GetMapping("/bookings/{id}") public ResponseEntity<Booking> booking(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ok(hotels.run(jwt, who -> reservations.get(who, id)));
    }
    @PostMapping("/bookings") public ResponseEntity<Booking> reserve(@AuthenticationPrincipal Jwt jwt, @RequestBody BookingInput in) {
        return created(hotels.run(jwt, who -> reservations.reserve(who, in)));
    }
    @PutMapping("/bookings/{id}") public ResponseEntity<Booking> modify(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestBody BookingChange in) {
        return ok(hotels.run(jwt, who -> reservations.modify(who, id, in)));
    }
    @PostMapping("/bookings/{id}/cancel") public ResponseEntity<Booking> cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ok(hotels.run(jwt, who -> reservations.cancel(who, id)));
    }
    @PostMapping("/bookings/{id}/check-in") public ResponseEntity<Booking> checkIn(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ok(hotels.run(jwt, who -> reservations.checkIn(who, id)));
    }
    @PostMapping("/bookings/{id}/check-out") public ResponseEntity<Booking> checkOut(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return ok(hotels.run(jwt, who -> reservations.checkOut(who, id)));
    }
}
