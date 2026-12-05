package com.parikshahub.allocationservice.allocation;

/** Seat + centre details needed to render an admit card. */
public record SeatDetail(long seatId, String seatNumber, long centreId, String centreName, String district) {
}
