package pl.gsmp.eventforge.api;

/** Migawka aktywnego eventu dla innych pluginów. */
public record ActiveEventInfo(
        String id,
        String templateId,
        String type,
        String mode,
        long endsAtMillis,
        int participants
) {
}
