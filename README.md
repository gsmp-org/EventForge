# EventForge

Plugin do customowych eventów na mapie SMP dla **Paper** i **Folia** (Minecraft 26.2).
Obsługuje kopie świata z przywracaniem stanu, strefy na żywo z ochroną przed griefem,
tryb wielu serwerów (MySQL + BungeeCord), ranking indywidualny i grupowy (kraje), nagrody
w G$ (Vault), tokeny eventowe i punkty rankingowe, oraz API dla innych pluginów.

## Wymagania

| Składnik | Wersja |
|---|---|
| Serwer | Paper / Folia **26.2** (`api-version: '26.2'`, `folia-supported: true`) |
| Java (runtime serwera) | **25** – wymóg Paper 26.2 |
| Java (kompilacja) | JDK 25 (kod źródłowy: `--release 21`) |
| Opcjonalnie | Vault + dostawca ekonomii (np. EssentialsX), BungeeCord/Velocity |

## Budowanie

```bash
mvn clean package
# wynik: target/eventforge-1.0.0.jar (shaded: HikariCP, sterowniki SQLite i MySQL)
```

Zależności `paper-api` i `VaultAPI` mają `scope=provided`. Repozytoria: `repo.papermc.io`, `jitpack.io`.

## Struktura pakietów

```
pl.gsmp.eventforge
├── EventForgePlugin      – cykl życia, składanie komponentów
├── core/                 – Tasks: opakowanie schedulerów Folia (Region/Entity/Global/Async)
├── config/               – Settings (config.yml), EventTemplate (rekordy), TemplateLoader (events.yml)
├── lang/                 – LangManager: PL/EN, MiniMessage, wykrywanie języka klienta
├── database/             – Database (HikariCP, SQLite/MySQL), repozytoria, zapisy asynchroniczne
├── economy/              – TokenService (tokeny), VaultHook (G$)
├── world/                – Zone, ZoneManager (zones.yml), WorldCloneManager (kopia świata)
├── scoring/              – EventScoreboard (punkty indywidualne + grupowe), CountryProvider
├── events/               – EventManager (cykl życia), EventInstance, EventArea, BlockChangeLog
├── rewards/              – RewardService (rozliczenie, kolejka nagród), PendingReward, RewardType
├── bungee/               – BungeeConnector (kanał Connect)
├── gui/                  – RankingMenu (podgląd rankingu)
├── api/                  – EventForgeAPI (publiczne API), EventForgeApiImpl, ActiveEventInfo
├── commands/             – /event, /eventadmin, /lang
└── listeners/            – wejście/wyjście, walka, bloki, zbieranie, GUI
```

## Pliki konfiguracyjne

| Plik | Zawartość |
|---|---|
| `config.yml` | serwer, język domyślny, magazyn (SQLite/MySQL), waluta, grupowanie krajów, BungeeCord |
| `events.yml` | szablony eventów (typ, tryb, czas, harmonogram, reguły, punktacja, nagrody) |
| `lang/lang_pl.yml`, `lang/lang_en.yml` | wszystkie komunikaty; kolejne języki: dodaj `lang/lang_xx.yml` |
| `zones.yml` | strefy tworzone przez `/eventadmin createzone` (generowany automatycznie) |

## Typy eventów (`type`)

- **`WAR`** – punkty za zabójstwa, liczone indywidualnie i dla grupy (kraju) gracza.
- **`KING_OF_THE_HILL`** – punkty za utrzymanie strefy (`hold-points-per-second`). Punkty dostaje
  tylko jedna grupa obecna w strefie; gdy w strefie są dwa obozy, strefa jest sporna i nikt nie zdobywa punktów.
- **`BOSS_HUNT`** – boss (`boss.entity`, `boss.name`) pojawia się w środku strefy; punkty za jego
  pokonanie (`boss-points`) i za zebranie celu (`collect-material` / `collect-points`).
- **`ANARCHY`** – globalne PvP i punkty za zabójstwa, bez grupowania.

## Tryby świata (`mode`)

### `WORLD_CLONE` – kopia świata (rollback przez usunięcie)
Przed startem plugin kopiuje folder `world.template-world` z szablonu (`events.yml`) do `world_event_<id>`. Kopiowanie idzie na wątku async, więc
nie blokuje regionów. Świat jest ładowany w `GlobalRegionScheduler`. Po evencie gracze wracają na
miejsce, świat jest wyładowywany i jego pliki usuwane. Główny świat i budowle nie są ruszane.
Pliki `session.lock` i `uid.dat` nie są kopiowane.

**Zalecenie:** przechowuj kopię mapy (np. `smp_template`) jako folder niezaładowany w grze, a nie
główny świat. Kopiowanie dużego świata trwa i zużywa I/O.

### `LIVE_ZONE` – strefa na żywo w głównym świecie
Event działa w wybranej strefie (`world.zone`). Gdy `rules.allow-block-break: false`, niszczenie
i stawianie bloków w strefie jest zablokowane. Gdy `restore-blocks: true`, plugin zapamiętuje
pierwszy stan każdego zmienionego bloku i po evencie go przywraca (każdy blok w swoim regionie).

### `SHARED_SERVER` – tryb wielu serwerów
Event działa na pod-serwerze będącym kopią mapy SMP. Wyniki i nagrody są w **wspólnej bazie MySQL**
(`storage.type: mysql`, ten sam `storage.mysql` na wszystkich serwerach). Każdy rekord ma `server_id`.
Nagrody są w kolejce w bazie, więc gracz odbierze je na dowolnym serwerze z pluginem po wejściu.
Do przenoszenia graczy służy `/eventadmin connect <serwer>` (wymaga `bungee.enabled: true`
i kanału BungeeCord na proxy).

## Komendy

| Komenda | Uprawnienie | Opis |
|---|---|---|
| `/event` | `eventforge.use` | otwiera ranking (GUI) |
| `/event info` | `eventforge.use` | informacje o trwającym evencie |
| `/event top` | `eventforge.use` | top 10 na czacie |
| `/event join` / `/event leave` | `eventforge.use` | dołączenie (teleport na spawn) / wyjście (powrót, punkty zostają) |
| `/event rewards` | `eventforge.use` | odbiór zaległych nagród |
| `/lang <pl\|en\|auto>` | `eventforge.use` | ręczny wybór języka (zapisywany w bazie) lub `auto` |
| `/eventadmin start <szablon> [all]` | `eventforge.admin` | start eventu; `all` dołącza wszystkich online |
| `/eventadmin stop` | `eventforge.admin` | zakończenie z nagrodami i przywróceniem stanu |
| `/eventadmin createzone <nazwa> [promień]` | `eventforge.admin` | strefa wokół gracza |
| `/eventadmin connect <serwer>` | `eventforge.admin` | przeniesienie online graczy (BungeeCord) |
| `/eventadmin list` / `reload` | `eventforge.admin` | lista szablonów / przeładowanie konfiguracji |

## Nagrody

Typy: `MONEY` (Vault, G$), `TOKENS`, `RANKING_POINTS`, `COMMAND` (`%player%` zastępowane nickiem).
Nagrody za miejsca (`players`, `groups`) i progi punktowe (`player-thresholds`) trafiają do kolejki
w bazie. Gracz online dostaje je od razu, offline przy kolejnym wejściu (lub przez `/event rewards`).
Nagroda grupowa (kraj) trafia do każdego członka grupy z listy uczestników.
Nagrody MONEY czekają w kolejce, dopóki nie ma Vault/ekonomii.

## API dla innych pluginów

```java
EventForgeAPI.get().ifPresent(api -> {
    api.giveTokens(player.getUniqueId(), player.getName(), 10);
    api.takeTokens(player.getUniqueId(), 5).thenAccept(ok -> { /* ... */ });
    api.addEventPoints(player.getUniqueId(), 3);            // punkty za czynność w evencie
    api.queueReward(player.getUniqueId(), RewardType.MONEY, 1000, null);
    boolean skipBorders = api.isTerritoryIgnored(location); // reguła ignore-territory-borders
});
```

Dodaj `EventForge` jako `compileOnly`/`provided` i wywołuj API tylko, gdy `EventForgeAPI.get()` jest obecne.

## Folia i wątkowość

- Plugin nie używa `BukkitScheduler`. Tryb `Tasks`: `RegionScheduler` (bloki w miejscu),
  `EntityScheduler` (gracz/encja, np. sprawdzanie strefy, teleport), `GlobalRegionScheduler`
  (tick eventu, tworzenie/usuwanie świata), `AsyncScheduler` (I/O, zapisy).
- Zapisy punktów są write-behind (co `flush-interval-seconds`) i przy końcu eventu.
  Rozgrywka nigdy nie czeka na bazę.
- Stan instancji jest w pamięci (`AtomicReference`, `ConcurrentHashMap`).

### Ograniczenia, o których trzeba wiedzieć
- **Tworzenie i wyładowywanie światów w runtime** zależy od serwera. Na Folia może być niedostępne.
  Wtedy start kończy się komunikatem `event.world-failed`, a główny świat pozostaje bez zmian.
- **Ignorowanie granic działek** (`ignore-territory-borders`) plugin udostępnia przez API
  (`isTerritoryIgnored`). Samych ochron działek (GriefPrevention, WorldGuard itd.) plugin nie
  wyłącza. Trzeba to zrobić po stronie tych pluginów, odpytując API.
- **Restart w trakcie eventu**: instancja dostaje status `ABORTED`, bez nagród. Przy starcie
  usuwane są pozostałe foldery `world_event_*`.
- Grupowanie krajów domyślnie opiera się na drużynach Scoreboard (`scoring.country-provider: team`).
  Inną logikę (np. z pluginu gildii) podłączasz, implementując `CountryProvider`.

## Bezpieczeństwo bazy

Zapytania używają `PreparedStatement`. Nazwy kolumn w `addColumn` pochodzą wyłącznie ze stałych
w kodzie, nigdy z danych gracza. SQLite działa na jednym połączeniu z `busy_timeout`.
