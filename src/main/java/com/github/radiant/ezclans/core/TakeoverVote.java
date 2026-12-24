package com.github.radiant.ezclans.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import com.github.radiant.ezclans.EzClans;

/**
 * A running vote to replace the absent leader of a clan with the member who started it.
 * Only data, the rules are in {@link Takeovers}.
 */
public class TakeoverVote {
	private final UUID candidate;
	private final long startedAt;
	private final boolean moderatorsOnly;
	//concurrent, because clans are also saved from an async task
	private final Map<UUID, Boolean> votes = new ConcurrentHashMap<UUID, Boolean>();

	public TakeoverVote(UUID candidate, long startedAt, boolean moderatorsOnly) {
		this.candidate = candidate;
		this.startedAt = startedAt;
		this.moderatorsOnly = moderatorsOnly;
		this.votes.put(candidate, true);
	}

	public UUID getCandidate() {
		return candidate;
	}

	public long getStartedAt() {
		return startedAt;
	}

	/** Whether only moderators vote. Otherwise there was no active moderator, and all active members do. */
	public boolean isModeratorsOnly() {
		return moderatorsOnly;
	}

	public void setVote(UUID voter, boolean aye) {
		votes.put(voter, aye);
	}

	/** @return true for aye, false for nay, null if the member has not voted */
	public Boolean getVote(UUID voter) {
		return votes.get(voter);
	}

	public Map<String, Object> serialize() {
		List<String> ayes = new ArrayList<String>();
		List<String> nays = new ArrayList<String>();
		votes.forEach((voter, aye) -> (aye ? ayes : nays).add(voter.toString()));
		Map<String, Object> result = new LinkedHashMap<String, Object>();
		result.put("candidate", candidate.toString());
		result.put("startedat", ""+startedAt);
		result.put("moderatorsonly", Boolean.toString(moderatorsOnly));
		result.put("ayes", ayes);
		result.put("nays", nays);
		return result;
	}

	/** Never throws: a damaged vote must not keep its clan from loading. */
	public static TakeoverVote deserialize(Object raw) {
		if (raw == null) {
			return null;
		}
		try {
			Map<?, ?> map = (Map<?, ?>) raw;
			TakeoverVote result = new TakeoverVote(
					UUID.fromString((String) map.get("candidate")),
					Long.parseLong((String) map.get("startedat")),
					Boolean.parseBoolean((String) map.get("moderatorsonly")));
			for (Object voter : (List<?>) map.get("ayes")) {
				result.setVote(UUID.fromString((String) voter), true);
			}
			for (Object voter : (List<?>) map.get("nays")) {
				result.setVote(UUID.fromString((String) voter), false);
			}
			return result;
		}
		catch (RuntimeException e) {
			EzClans.plugin.getLogger().log(Level.WARNING, "Dropped an unreadable takeover vote", e);
			return null;
		}
	}
}
