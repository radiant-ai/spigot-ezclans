package com.github.radiant.ezclans.core;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.bukkit.Bukkit;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.SerializableAs;
import org.bukkit.entity.Player;

@SerializableAs("ClanMember")
public class ClanMember implements Cloneable, ConfigurationSerializable {
	private static final long LAST_SEEN_UNKNOWN = -1;
	
	private String name;
	private final UUID uuid;
	private Date joinDate;
	private boolean clanPvp;
	private String status;
	private Clan clan;
	private volatile long lastSeen = LAST_SEEN_UNKNOWN;
	
	public ClanMember(Player p, Clan c) {
		this.uuid = p.getUniqueId();
		this.joinDate = new Date();
		this.status = "member";
		this.name = p.getName();
		this.clanPvp = false;
		this.clan = c;
		Clans.addMember(this);
	}
	
	public ClanMember(UUID u, String name, Clan c) {
		this.uuid = u;
		this.joinDate = new Date();
		this.status = "member";
		this.name = name;
		this.clanPvp = false;
		this.clan = c;
		Clans.addMember(this);
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public Date getJoinDate() {
		return joinDate;
	}

	public void setJoinDate(Date joinDate) {
		this.joinDate = joinDate;
	}

	public boolean isClanPvp() {
		return clanPvp;
	}

	public void setClanPvp(boolean clanPvp) {
		this.clanPvp = clanPvp;
	}

	public UUID getUuid() {
		return uuid;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public Clan getClan() {
		return clan;
	}

	public void setClan(Clan clan) {
		this.clan = clan;
	}
	
	/**
	 * When the player was last on this server, 0 if never. Kept up to date by the join and quit events and saved
	 * with the clan. The server's own date is asked only if there is none yet: that reads the player's file, and
	 * the date in it also changes when somebody edits the inventory of an offline player. Main thread only.
	 */
	public long getLastSeen() {
		if (lastSeen == LAST_SEEN_UNKNOWN) {
			lastSeen = Bukkit.getOfflinePlayer(uuid).getLastSeen();
		}
		return lastSeen;
	}
	
	public void setLastSeen(long lastSeen) {
		this.lastSeen = lastSeen;
	}
	
	/** Whether the player was on the server within the configured number of days before that moment, or after it. */
	public boolean isActive(long at) {
		return getLastSeen() >= at - TimeUnit.DAYS.toMillis(Clans.inactiveDays);
	}
	
	public void setAsLeader() {
		this.status = "leader";
		clan.setLeader(this);
	}
	
	public boolean isLeader() {
		return status.equals("leader");
	}
	
	public boolean isModerator() {
		return this.status.equals("moderator");
	}
	
	public void setModerator() {
		this.status = "moderator";
	}
	
	public void setMember() {
		this.status = "member";
	}

	@Override
	public Map<String, Object> serialize() {
		LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
		result.put("name", name);
		result.put("uuid", uuid.toString());
		result.put("status", status);
		result.put("joindate", ""+joinDate.getTime());
		result.put("clanpvp", Boolean.toString(clanPvp));
		result.put("clan", clan.getId().toString());
		if (lastSeen != LAST_SEEN_UNKNOWN) {
			result.put("lastseen", ""+lastSeen);
		}
		return result;
	}
	
	public static ClanMember deserialize(Map<String, Object> map, Clan clanRef) {
		UUID uuid = UUID.fromString((String)map.get("uuid"));
		String name = (String) map.get("name");
		//UUID clanId = UUID.fromString((String)map.get("clan"));
		String status = (String) map.get("status");
		boolean clanpvp = Boolean.parseBoolean((String) map.get("clanpvp"));
		Date joinDate = new Date(Long.parseLong((String) map.get("joindate")));
		ClanMember result = new ClanMember(uuid, name, clanRef);
		result.setStatus(status);
		result.setClanPvp(clanpvp);
		result.setJoinDate(joinDate);
		if (map.get("lastseen") instanceof String lastSeen) {
			result.setLastSeen(Long.parseLong(lastSeen));
		}
		return result;
	}
}
