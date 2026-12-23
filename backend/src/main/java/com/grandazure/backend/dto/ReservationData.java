package com.grandazure.backend.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class ReservationData {
    private ReservationData() {}
    public record RoomInput(String roomNumber, String roomType, Integer floor, BigDecimal price, Integer capacity) {}
    public record Room(long roomId, String roomNumber, String roomType, int floor, BigDecimal price, int capacity, String status) {}
    public record BookingInput(Long roomId, Long customerId, LocalDate checkIn, LocalDate checkOut, Integer guestCount) {}
    public record BookingChange(LocalDate checkIn, LocalDate checkOut, Integer guestCount) {}
    /** checkIn and checkOut are the booked dates; the actual ones are null until they happen (and on older stays). */
    public record Booking(long bookingId, long customerId, long roomId, LocalDate checkIn, LocalDate checkOut, int guestCount,
    BigDecimal nightlyRate, BigDecimal totalAmount, String bookingStatus, String paymentStatus, Instant actualCheckIn, Instant actualCheckOut, LocalDate roomHeldUntil) {}
    public record GuestInput(String fullName, String email, String phone, String address) {}
    public record Guest(long customerId, String fullName, String email, String phone, String address) {}
    public record RoomState(String status) {}
}
