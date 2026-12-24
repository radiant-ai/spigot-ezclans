package com.github.radiant.ezclans.db;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.UUID;
import java.util.logging.Level;

import org.bukkit.configuration.InvalidConfigurationException;

import com.github.radiant.ezclans.EzClans;
import com.github.radiant.ezclans.core.Clan;
import com.github.radiant.ezclans.core.ClanMember;
import com.github.radiant.ezclans.core.Clans;
import com.github.radiant.ezclans.lang.CustomConfig;

public class DBYml implements IDBConnector {

	public CustomConfig clans;
	private final List<Map<String, Object>> unreadable = new ArrayList<Map<String, Object>>();
	
	public DBYml(EzClans plugin) {
		clans = new CustomConfig(plugin, "clans.yml");
		try {
			clans.loadOrThrow();
			if (new File(plugin.getDataFolder(), "clans.yml").exists() && !clans.getCustomConfig(false).isList("clans")) {
				throw new IOException("there is no list of clans in it");
			}
		}
		catch (IOException | InvalidConfigurationException exception) {
			//going on would mean no clans, and the next save would overwrite them all
			throw new IllegalStateException("Can't read clans.yml, EzClans stays off to protect it. Repair the file or take one from the folder backups", exception);
		}
		clans.scheduleBackup(2000, 36000);
	}

	@Override
	public synchronized void loadClans() {
		Map<UUID, Clan> result = new HashMap<UUID, Clan>();
		unreadable.clear();
		for (Map<String, Object> clanMap : getSavedClans()) {
			try {
				Clan clan = Clan.deserialize(clanMap);
				result.put(clan.getId(), clan);
			}
			catch (Exception exception) {
				unreadable.add(clanMap);
				EzClans.plugin.getLogger().log(Level.SEVERE, "Failed to load clan " + clanMap.get("name")
						+ ". It is missing in the game, but its entry stays in clans.yml", exception);
			}
		}
		refreshMembers(result);
		Clans.setClans(result);
	}
	
	/** The entries of clans.yml as they were loaded or last saved. */
	@SuppressWarnings("unchecked")
	private List<Map<String, Object>> getSavedClans() {
		List<?> list = clans.getCustomConfig(false).getList("clans");
		return list == null ? List.of() : (List<Map<String, Object>>) list;
	}
	
	public void refreshMembers(Map<UUID, Clan> clans) {
		Iterator<Entry<UUID, Clan>> mapIterator = clans.entrySet().iterator();
		HashMap<UUID, ClanMember> members = new HashMap<UUID, ClanMember>();
		while (mapIterator.hasNext()) { 
			Entry<UUID, Clan> mapElement = (Entry<UUID, Clan>)mapIterator.next(); 
			for (ClanMember m : mapElement.getValue().getMembers()) {
				members.put(m.getUuid(),m);
			}
        }
		Clans.setMembers(members);
	}

	/** A clan is never left out: if it can't be loaded or saved, its last good entry is written again. */
	@Override
	public synchronized boolean saveClans(Map<UUID, Clan> map) {
		if (map == null || map.isEmpty()) {
			return false;
		}
		List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
		for (Clan clan : new ArrayList<Clan>(map.values())) {
			try {
				list.add(clan.serialize());
			}
			catch (Exception exception) {
				EzClans.plugin.getLogger().log(Level.SEVERE, "Error saving clan " + clan.getName() + ", keeping its last saved state", exception);
				getSavedClans().stream()
						.filter(saved -> clan.getId().toString().equals(saved.get("id")))
						.findAny().ifPresent(list::add);
			}
		}
		list.addAll(unreadable);
		clans.getCustomConfig(false).set("clans", list);
		clans.saveCustomConfig();
		return true;
	}
}
