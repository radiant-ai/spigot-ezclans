package com.github.radiant.ezclans;

import com.github.radiant.ezclans.events.LoginEvent;
import org.bukkit.Bukkit;
import org.bukkit.configuration.serialization.ConfigurationSerialization;
import org.bukkit.plugin.java.JavaPlugin;

import com.github.radiant.ezclans.commands.ClanCommandExecutor;
import com.github.radiant.ezclans.commands.CommandManager;
import com.github.radiant.ezclans.core.Clan;
import com.github.radiant.ezclans.core.ClanMember;
import com.github.radiant.ezclans.core.Clans;
import com.github.radiant.ezclans.core.Takeovers;
import com.github.radiant.ezclans.db.DBYml;
import com.github.radiant.ezclans.db.IDBConnector;
import com.github.radiant.ezclans.events.ChatEvent;
import com.github.radiant.ezclans.events.PlayerMove;
import com.github.radiant.ezclans.events.PvpEvent;
import com.github.radiant.ezclans.integrations.ClanTabCompleter;
import com.github.radiant.ezclans.integrations.EzEconomy;
import com.github.radiant.ezclans.integrations.EzPlaceholder;
import com.github.radiant.ezclans.lang.Lang;
import com.github.radiant.ezclans.logs.EzLogs;
import com.github.radiant.ezclans.logs.InventoryListener;

public class EzClans extends JavaPlugin {
	public static IDBConnector db;
	public static EzClans plugin;
	
	public void onEnable() {
		plugin = this;
		if (!EzEconomy.setupEconomy() ) {
            Bukkit.getLogger().severe(String.format("[%s] - Disabled due to no Vault dependency found!", getDescription().getName()));
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
		if(Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
			new EzPlaceholder(this).register();
        }
		Lang.initialize(this);
		enableSerialization();
		registerCommands();
		loadConfigs();
		loadDB();
		CommandManager.initialize(this);
		EzLogs.initialize(this);
		registerEvents();
		Takeovers.initialize(this);
	}
	
	public void onDisable() {
		EzLogs.flush();
		if (db != null) {
			db.saveClans(Clans.clans);
		}
	}
	
	private void registerCommands() {
		this.getCommand("clan").setExecutor(new ClanCommandExecutor());
		this.getCommand("adminclan").setExecutor(new ClanCommandExecutor());
		this.getCommand("clan").setTabCompleter(new ClanTabCompleter());
		this.getCommand("adminclan").setTabCompleter(new ClanTabCompleter());
	}
	
	private void registerEvents() {
		getServer().getPluginManager().registerEvents(new PlayerMove(), this);
		getServer().getPluginManager().registerEvents(new PvpEvent(), this);
		getServer().getPluginManager().registerEvents(new ChatEvent(this), this);
		getServer().getPluginManager().registerEvents(new InventoryListener(), this);
		getServer().getPluginManager().registerEvents(new LoginEvent(), this);
	}
	
	private void loadConfigs() {
		getConfig().options().copyDefaults(true);
		saveConfig();
		Clans.loadConfig(getConfig());
	}
	
	private void loadDB() {
		db = new DBYml(this);
		db.loadClans();
		Clans.loadLastSeen();
	}
	
	private void enableSerialization() {
		ConfigurationSerialization.registerClass(Clan.class, "Clan");
		ConfigurationSerialization.registerClass(ClanMember.class, "Clan");
	}
	
	/** For changes that must not be lost in a crash before the next regular save. */
	public void saveSoon() {
		Bukkit.getScheduler().runTaskAsynchronously(this, () -> db.saveClans(Clans.getClans()));
	}
	
	public boolean reload() {
		db.saveClans(Clans.clans);
		loadConfigs();
		loadDB();
		Lang.initialize(this);
		return true;
	}
	
	public void backup() {
		
	}
}
