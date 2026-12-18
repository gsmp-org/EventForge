package pl.gsmp.eventforge.events;

/** Gdzie rozgrywa się event. */
public enum WorldMode {
    /** Kopia świata (world_event_<id>) – po evencie usuwana, główny świat nietknięty. */
    WORLD_CLONE,
    /** Strefa na żywo w głównym świecie z blokadą bloków (allow-block-break) i opcjonalnym przywracaniem. */
    LIVE_ZONE,
    /** Pod-serwer będący kopią mapy SMP; wyniki i nagrody w wspólnej bazie MySQL. */
    SHARED_SERVER
}
