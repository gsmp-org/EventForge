package pl.gsmp.eventforge.rewards;

/** Rodzaje nagród. */
public enum RewardType {
    /** Waluta G$ przez Vault (wymaga ekonomii). */
    MONEY,
    /** Tokeny eventowe (saldo w bazie EventForge). */
    TOKENS,
    /** Punkty rankingowe globalne (w bazie EventForge). */
    RANKING_POINTS,
    /** Komenda wykonana z konsoli; {@code %player%} zastępowane nickiem. */
    COMMAND
}
