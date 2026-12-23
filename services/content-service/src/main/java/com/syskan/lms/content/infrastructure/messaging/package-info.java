/**
 * Kafka plumbing: listeners (thin: parse, then hand to an application service),
 * the transactional outbox (writer + relay) and duplicate detection.
 * Message shapes and rules: contracts/events/ at the repo root.
 */
package com.syskan.lms.content.infrastructure.messaging;
