package pl.gsmp.eventforge.events;

/** Rodzaj mechaniki eventu. */
public enum EventType {
    /** Punkty za zabójstwa (indywidualnie + dla kraju). */
    WAR,
    /** Punkty za utrzymanie strefy, tylko gdy w strefie jest jedna grupa. */
    KING_OF_THE_HILL,
    /** Boss w środku strefy + punkty za zabójstwa i zebrane cele. */
    BOSS_HUNT,
    /** Globalne PvP, punkty za zabójstwa, bez grupowania. */
    ANARCHY
}
