package com.bankingsystem.contract;

import java.time.Instant;

/**
 * One audit event, in the one shape every service answers with, so the admin screen can put the
 * user service, the account service, the loan service and the card service in a single table.
 * Each service keeps its own audit table and writes its own rows; nothing is posted through a
 * queue, so a read cannot lose an event.
 *
 * source              which service's table the row came from
 * actorUsername       who did it, as recorded where the action happened
 * subjectCustomerId   whose account it touched, when the action was an admin acting on a customer
 * action              the stable name of what was done
 * reason              what the person who did it said, when they had to give one
 */
public record AuditEntryDto(
        Long id,
        String source,
        Instant occurredAt,
        String actorUsername,
        Long actorUserId,
        Long subjectCustomerId,
        Long subjectUserId,
        String action,
        String details,
        String detailsCode,
        String detailsParam,
        String detailsParam2,
        String reason,
        String ipAddress) {
}
