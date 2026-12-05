package com.parikshahub.allocationservice.allocation;

/** One unallocated seat, joined with its centre's district for matching. */
public record SeatWithDistrict(long id, long centreId, String district, String seatNumber, boolean accessible) {
}
