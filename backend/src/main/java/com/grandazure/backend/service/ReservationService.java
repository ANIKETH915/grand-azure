package com.grandazure.backend.service;

import com.grandazure.backend.dto.ReservationData.*;
import com.grandazure.backend.service.reservation.*;
import java.time.LocalDate;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public transaction boundary for room, guest and reservation operations. */
@Service
@Profile("postgres")
public class ReservationService {
    private final RoomOperations roomOperations;

    private final GuestOperations guestOperations;

    private final BookingOperations bookingOperations;

    public ReservationService(JdbcTemplate jdbc, AuthService auth) {
        roomOperations = new RoomOperations(jdbc, auth);
        guestOperations = new GuestOperations(jdbc, auth);
        bookingOperations = new BookingOperations(jdbc, auth);
    }

    public List<Room> rooms(String subject, int limit, int offset) {
        return roomOperations.rooms(subject, limit, offset);
    }

    public List<Room> rooms(String subject, String q, int limit, int offset) {
        return roomOperations.rooms(subject, q, limit, offset);
    }

    public List<Room> available(String subject, LocalDate start, LocalDate end, int count, int limit, int offset) {
        return roomOperations.available(subject, start, end, count, limit, offset);
    }

    @Transactional
    public Room createRoom(String subject, RoomInput in) {
        return roomOperations.createRoom(subject, in);
    }

    @Transactional
    public Room updateRoom(String subject, long roomId, RoomInput in) {
        return roomOperations.updateRoom(subject, roomId, in);
    }

    @Transactional
    public Room changeRoomState(String subject, long roomId, RoomState in) {
        return roomOperations.changeRoomState(subject, roomId, in);
    }

    public List<Guest> guests(String subject, int limit, int offset) {
        return guestOperations.guests(subject, limit, offset);
    }

    public List<Guest> guests(String subject, String q, int limit, int offset) {
        return guestOperations.guests(subject, q, limit, offset);
    }

    @Transactional
    public Guest createGuest(String subject, GuestInput in) {
        return guestOperations.createGuest(subject, in);
    }

    @Transactional
    public Guest updateGuest(String subject, long customerId, GuestInput in) {
        return guestOperations.updateGuest(subject, customerId, in);
    }

    public List<Booking> bookings(String subject, int limit, int offset) {
        return bookingOperations.bookings(subject, limit, offset);
    }

    public List<Booking> bookings(String subject, String q, String status, Long customerId, Long bookingId, String roomNumber, Integer year, LocalDate from, LocalDate to, LocalDate checkIn, LocalDate checkOut, int limit, int offset) {
        return bookingOperations.bookings(subject, q, status, customerId, bookingId, roomNumber, year, from, to, checkIn, checkOut, limit, offset);
    }

    public Booking get(String subject, long bookingId) {
        return bookingOperations.get(subject, bookingId);
    }

    @Transactional
    public Booking reserve(String subject, BookingInput in) {
        return bookingOperations.reserve(subject, in);
    }

    @Transactional
    public Booking modify(String subject, long bookingId, BookingChange in) {
        return bookingOperations.modify(subject, bookingId, in);
    }

    @Transactional
    public Booking cancel(String subject, long bookingId) {
        return bookingOperations.cancel(subject, bookingId);
    }

    @Transactional
    public Booking checkIn(String subject, long bookingId) {
        return bookingOperations.checkIn(subject, bookingId);
    }

    @Transactional
    public Booking checkOut(String subject, long bookingId) {
        return bookingOperations.checkOut(subject, bookingId);
    }
}
