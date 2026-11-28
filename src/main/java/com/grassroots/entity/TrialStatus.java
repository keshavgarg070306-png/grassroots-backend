package com.grassroots.entity;

/**
 * Represents the lifecycle status of a scheduled physical trial.
 */
public enum TrialStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    RESCHEDULE_REQUESTED,
    COMPLETED,
    CANCELLED
}
