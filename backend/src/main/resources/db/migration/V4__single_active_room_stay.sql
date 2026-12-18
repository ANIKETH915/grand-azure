-- Protect physical occupancy even when a guest stays beyond scheduled checkout.
CREATE UNIQUE INDEX uq_one_checked_in_booking_per_room ON bookings(room_id) WHERE booking_status='CHECKED_IN';
