package com.parikshahub.allocationservice.allocation;

import java.util.List;

/** Summary returned by one allocation run. */
public record AllocationRunResult(int allocatedCount, List<Long> unallocatedCandidateIds) {
}
