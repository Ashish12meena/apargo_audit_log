package com.apargo.services.audit.application.query;

import java.util.Locale;
import java.util.Map;

import com.apargo.platform.contract.audit.AuditEntityDto;

/**
 * Display titles of activity-feed items, built from {@code eventType} and {@code entity.name}.
 * An event type without an entry here (one added to the allow-list later) gets a title made from its
 * own words, e.g. {@code SEGMENT_CREATED} becomes {@code Segment created}.
 */
final class ActivityTitles {

    /** Subject and verb; the entity name, when there is one, goes between them in quotes. */
    private record Phrase(String subject, String verb) {
    }

    static final int MAX_NAME_LENGTH = 120;

    private static final Map<String, Phrase> PHRASES = Map.ofEntries(
            Map.entry("CAMPAIGN_LAUNCHED", new Phrase("Campaign", "launched")),
            Map.entry("CAMPAIGN_STARTED", new Phrase("Campaign", "started sending")),
            Map.entry("CAMPAIGN_COMPLETED", new Phrase("Campaign", "completed")),
            Map.entry("CAMPAIGN_CANCELLED", new Phrase("Campaign", "cancelled")),
            Map.entry("CAMPAIGN_PAUSED", new Phrase("Campaign", "paused")),
            Map.entry("TEMPLATE_APPROVED", new Phrase("Template", "approved")),
            Map.entry("TEMPLATE_REJECTED", new Phrase("Template", "rejected")),
            Map.entry("TEMPLATE_PAUSED", new Phrase("Template", "paused")),
            Map.entry("TEMPLATE_DISABLED", new Phrase("Template", "disabled")),
            Map.entry("CONTACT_IMPORT_PROCESSED", new Phrase("Contact import", "finished")),
            Map.entry("CONTACT_EXPORT_GENERATED", new Phrase("Contact export", "ready")),
            Map.entry("PHONE_NUMBER_CREATED", new Phrase("Phone number", "added")),
            Map.entry("WABA_ACCOUNT_STATUS_CHANGED", new Phrase("WhatsApp account", "status changed")),
            Map.entry("TEAM_MEMBER_ADDED", new Phrase("Team member", "added")),
            Map.entry("MESSAGING_SETTINGS_UPDATED", new Phrase("Messaging settings", "updated")));

    private ActivityTitles() {
    }

    static String of(String eventType, AuditEntityDto entity) {
        String name = entity == null ? null : clean(entity.name());
        Phrase phrase = PHRASES.get(eventType);
        if (phrase == null) {
            String words = humanize(eventType);
            return name == null ? words : words + ": " + name;
        }
        return name == null
                ? phrase.subject() + " " + phrase.verb()
                : phrase.subject() + " \"" + name + "\" " + phrase.verb();
    }

    private static String clean(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String trimmed = name.strip();
        return trimmed.length() <= MAX_NAME_LENGTH ? trimmed : trimmed.substring(0, MAX_NAME_LENGTH - 3) + "...";
    }

    private static String humanize(String eventType) {
        String words = eventType.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}
