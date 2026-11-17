package com.bugtracker.domain;

/**
 * Result of the tester's review of a fix record: PENDING while awaiting review,
 * then APPROVED (ticket closed) or REJECTED (ticket reopened).
 */
public enum FixVerdict {
    PENDING,
    APPROVED,
    REJECTED
}
