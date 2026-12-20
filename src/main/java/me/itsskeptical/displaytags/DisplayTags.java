package me.itsskeptical.displaytags;

import me.itsskeptical.displaytags.commands.DisplayTagsCommand;
import me.itsskeptical.displaytags.config.DisplayTagsConfig;
import me.itsskeptical.displaytags.listeners.PetNametagListener;
import me.itsskeptical.displaytags.listeners.PlayerListener;
import me.itsskeptical.displaytags.nametags.NametagManager;
import me.itsskeptical.displaytags.nametags.NametagScheduler;
import me.itsskeptical.displaytags.utils.UpdateChecker;
import me.itsskeptical.displaytags.utils.handlers.NametagHandler;
import me.itsskeptical.displaytags.utils.helpers.DependencyHelper;
import me.itsskeptical.displaytags.utils.helpers.MessageHelper;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public final class DisplayTags extends JavaPlugin {
    private static DisplayTags instance;

    private static UpdateChecker updateChecker;
    private static DisplayTagsConfig config;
    private NametagManager nametagManager;
    private NametagScheduler nametagScheduler;
    private PetNametagListener petNametagListener;

    @Override
    public void onEnable() {
        instance = this;
        updateChecker = new UpdateChecker(this, "voqEPXf8");
        PluginManager pluginManager = getServer().getPluginManager();

        // Configuration
        saveDefaultConfig();
        config = new DisplayTagsConfig(this);
        config.load();

        // Nametags
        this.nametagManager = new NametagManager();
        this.nametagScheduler = new NametagScheduler(this);
        nametagScheduler.start();

        // Register Listeners & Commands
        pluginManager.registerEvents(new PlayerListener(), this);

        // Tamed pets inherit their owner's scoreboard team; keep their vanilla
        // name tags visible while player name tags are hidden by DisplayTags.
        this.petNametagListener = new PetNametagListener(this);
        pluginManager.registerEvents(this.petNametagListener, this);
        this.petNametagListener.register();
        this.petNametagListener.refresh();
        if (config().getNametagConfig().isFixPetNametags()) {
            getLogger().info("Pet nametag fix enabled.");
        }

        registerCommands();

        // Other
        DependencyHelper.load();
        NametagHandler.load();
        checkForUpdates(getServer().getConsoleSender());

        String version = getPluginMeta().getVersion();
        getLogger().info(String.format("DisplaysTags v%s has been enabled.", version));
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        if (petNametagListener != null) {
            petNametagListener.unregister();
        }
        nametagScheduler.stop();
        getLogger().info("DisplayTags has been disabled.");
    }

    private void registerCommands() {
        getServer().getCommandMap().register(
                "displaytags",
                new DisplayTagsCommand(this)
        );
    }

    public void checkForUpdates(CommandSender sender) {
        String version = this.getPluginMeta().getVersion();
        String baseVersion = version.split("-")[0];
        updateChecker.getLatestVersion((latest) -> {
            if (latest == null) return;

            String latestBase = latest.split("-")[0];
            if (compareVersions(baseVersion, latestBase) >= 0) {
                MessageHelper.success(sender, "This server is using the latest version of DisplayTags (v{latest}).".replace("{latest}", baseVersion));
            } else {
                List<String> text = new ArrayList<>();
                text.add("This server is running an outdated version of DisplayTags (v{current})".replace("{current}", version));
                text.add("<u><click:open_url:'{url}'><hover:show_text:'<#00BFFF>➡ <reset><u>{url}'>Click to download the latest version (v{latest})".replace("{latest}", latest)
                        .replace("{url}", "https://modrinth.com/plugin/displaytags/version/" + latest)
                );
                text.forEach((line) -> MessageHelper.warning(sender, line));
            }
        });
    }

    private static int compareVersions(String current, String latest) {
        String[] currentParts = current.split("\\.");
        String[] latestParts = latest.split("\\.");
        int length = Math.max(currentParts.length, latestParts.length);
        for (int i = 0; i < length; i++) {
            int currentPart = parseVersionPart(i < currentParts.length ? currentParts[i] : "0");
            int latestPart = parseVersionPart(i < latestParts.length ? latestParts[i] : "0");
            if (currentPart != latestPart) {
                return Integer.compare(currentPart, latestPart);
            }
        }
        return 0;
    }

    private static int parseVersionPart(String part) {
        int value = 0;
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (!Character.isDigit(c)) break;
            value = value * 10 + (c - '0');
        }
        return value;
    }

    public boolean reloadPlugin() {
        try {
            getLogger().info("Reloading...");
            config.reload();
            nametagScheduler.stop();
            nametagManager.removeAll();
            if (config().getNametagConfig().isEnabled()) {
                nametagManager.createAll();
                nametagScheduler.start();
            }
            petNametagListener.refresh();

            getLogger().info("Reloaded!");
            return true;
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Failed to reload plugin: " + e.getMessage(), e);
            return false;
        }
    }

    public static DisplayTags getInstance() {
        return instance;
    }

    public DisplayTagsConfig config() {
        return config;
    }

    public NametagManager getNametagManager() {
        return nametagManager;
    }
}
