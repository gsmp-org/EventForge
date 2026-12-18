package pl.gsmp.eventforge;

import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import pl.gsmp.eventforge.api.EventForgeAPI;
import pl.gsmp.eventforge.api.EventForgeApiImpl;
import pl.gsmp.eventforge.bungee.BungeeConnector;
import pl.gsmp.eventforge.commands.EventAdminCommand;
import pl.gsmp.eventforge.commands.EventCommand;
import pl.gsmp.eventforge.commands.LangCommand;
import pl.gsmp.eventforge.config.Settings;
import pl.gsmp.eventforge.config.TemplateLoader;
import pl.gsmp.eventforge.database.Database;
import pl.gsmp.eventforge.database.EventRepository;
import pl.gsmp.eventforge.database.PlayerRepository;
import pl.gsmp.eventforge.database.RewardRepository;
import pl.gsmp.eventforge.economy.TokenService;
import pl.gsmp.eventforge.economy.VaultHook;
import pl.gsmp.eventforge.events.EventManager;
import pl.gsmp.eventforge.lang.LangManager;
import pl.gsmp.eventforge.listeners.BlockRuleListener;
import pl.gsmp.eventforge.listeners.CollectListener;
import pl.gsmp.eventforge.listeners.CombatListener;
import pl.gsmp.eventforge.listeners.MenuListener;
import pl.gsmp.eventforge.listeners.PlayerLifecycleListener;
import pl.gsmp.eventforge.rewards.RewardService;
import pl.gsmp.eventforge.scoring.CountryProvider;
import pl.gsmp.eventforge.world.WorldCloneManager;
import pl.gsmp.eventforge.world.ZoneManager;

import java.sql.SQLException;
import java.util.Objects;
import java.util.logging.Level;

/**
 * Punkt wejścia pluginu. Trzyma referencje do menedżerów; wszystkie komponenty
 * są tworzone w {@link #onEnable()} i zwalniane w {@link #onDisable()}.
 */
public final class EventForgePlugin extends JavaPlugin {

    private Settings settings;
    private LangManager lang;
    private Database database;
    private PlayerRepository players;
    private EventRepository events;
    private RewardRepository rewardRepository;
    private TokenService tokens;
    private ZoneManager zones;
    private TemplateLoader templates;
    private WorldCloneManager worldClones;
    private CountryProvider countryProvider;
    private RewardService rewards;
    private EventManager eventManager;
    private BungeeConnector bungee;
    private VaultHook vault;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = Settings.load(getConfig());

        lang = new LangManager(this);
        lang.load(settings.defaultLanguage());

        try {
            database = new Database(this, settings);
            database.start();
        } catch (SQLException ex) {
            getLogger().log(Level.SEVERE, "Nie można połączyć się z bazą danych – plugin zostanie wyłączony.", ex);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        players = new PlayerRepository(database);
        events = new EventRepository(database);
        rewardRepository = new RewardRepository(database);
        tokens = new TokenService(players);

        zones = new ZoneManager(this);
        zones.load();
        templates = new TemplateLoader(this);
        templates.load();
        worldClones = new WorldCloneManager(this);

        countryProvider = "none".equals(settings.countryProvider())
                ? CountryProvider.none()
                : CountryProvider.scoreboardTeams();

        rewards = new RewardService(this);
        bungee = new BungeeConnector(this);
        bungee.register();

        if (Bukkit.getPluginManager().getPlugin("Vault") != null) {
            vault = new VaultHook();
            if (!vault.hook()) {
                getLogger().warning("Vault jest obecny, ale brak dostawcy ekonomii – nagrody w walucie zostaną wstrzymane.");
                vault = null;
            }
        } else {
            getLogger().warning("Vault nie jest zainstalowany – nagrody w walucie (MONEY) będą wstrzymane.");
        }

        eventManager = new EventManager(this);
        eventManager.startTimers();

        // Pozostałości po awarii: aktywne wpisy tego serwera oznaczamy jako ABORTED, a światy eventów usuwamy.
        events.recoverStale(settings.serverId());
        worldClones.cleanupLeftovers();

        registerListeners();
        registerCommands();
        registerApi();

        getLogger().info("EventForge włączony. Szablony: " + templates.all().size()
                + ", magazyn: " + (settings.mysql() ? "MySQL" : "SQLite")
                + ", serwer: " + settings.serverId() + ", Folia-safe: tak.");
    }

    @Override
    public void onDisable() {
        if (eventManager != null) {
            eventManager.shutdown();
        }
        if (database != null) {
            database.close();
        }
    }

    /** Przeładowuje config.yml, języki, szablony i strefy (bez zmiany magazynu danych – to wymaga restartu). */
    public void reloadAll() {
        reloadConfig();
        settings = Settings.load(getConfig());
        lang.load(settings.defaultLanguage());
        templates.load();
        zones.load();
    }

    private void registerListeners() {
        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new PlayerLifecycleListener(this), this);
        pm.registerEvents(new CombatListener(this), this);
        pm.registerEvents(new BlockRuleListener(this), this);
        pm.registerEvents(new CollectListener(this), this);
        pm.registerEvents(new MenuListener(), this);
    }

    private void registerCommands() {
        EventCommand eventCommand = new EventCommand(this);
        Objects.requireNonNull(getCommand("event")).setExecutor(eventCommand);
        Objects.requireNonNull(getCommand("event")).setTabCompleter(eventCommand);

        EventAdminCommand adminCommand = new EventAdminCommand(this);
        Objects.requireNonNull(getCommand("eventadmin")).setExecutor(adminCommand);
        Objects.requireNonNull(getCommand("eventadmin")).setTabCompleter(adminCommand);

        LangCommand langCommand = new LangCommand(this);
        Objects.requireNonNull(getCommand("lang")).setExecutor(langCommand);
        Objects.requireNonNull(getCommand("lang")).setTabCompleter(langCommand);
    }

    private void registerApi() {
        Bukkit.getServicesManager().register(EventForgeAPI.class, new EventForgeApiImpl(this), this, ServicePriority.Normal);
    }

    // ---------------------------------------------------------------- dostęp do komponentów

    public static EventForgePlugin get() {
        return getPlugin(EventForgePlugin.class);
    }

    public Settings settings() { return settings; }
    public LangManager lang() { return lang; }
    public Database database() { return database; }
    public PlayerRepository players() { return players; }
    public EventRepository events() { return events; }
    public RewardRepository rewardRepository() { return rewardRepository; }
    public TokenService tokens() { return tokens; }
    public ZoneManager zones() { return zones; }
    public TemplateLoader templates() { return templates; }
    public WorldCloneManager worldClones() { return worldClones; }
    public CountryProvider countryProvider() { return countryProvider; }
    public RewardService rewards() { return rewards; }
    public EventManager eventManager() { return eventManager; }
    public BungeeConnector bungee() { return bungee; }
    /** Może zwrócić {@code null}, gdy Vault/ekonomia nie są dostępne. */
    public VaultHook vault() { return vault; }
}
