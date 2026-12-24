package com.github.radiant.ezclans.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import com.github.radiant.ezclans.EzClans;
import com.github.radiant.ezclans.commands.CommandException;
import com.github.radiant.ezclans.commands.CommandManager;
import com.github.radiant.ezclans.lang.Lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * Replacing a leader who no longer plays. An active moderator, or any active member if there is no active
 * moderator, starts a vote. It passes as soon as more than half of those who may vote said aye, at once if there
 * is nobody else, and fails when its time is over. The leader coming back cancels it. Main thread only.
 */
public class Takeovers {
	private static final int CHECK_INTERVAL_TICKS = 1200;

	public static void initialize(EzClans plugin) {
		Bukkit.getScheduler().runTaskTimer(plugin, Takeovers::checkAll, CHECK_INTERVAL_TICKS, CHECK_INTERVAL_TICKS);
	}

	/** Throws if this member may not start a vote in their clan now. */
	public static void checkCanStart(ClanMember member) throws CommandException {
		Clan clan = member.getClan();
		long now = System.currentTimeMillis();
		if (member.isLeader()) {
			throw new CommandException(Lang.getLang("cant_be_leader"));
		}
		if (clan.getLeader().isActive(now)) {
			throw new CommandException(String.format(Lang.getLang("takeover_leader_active"), clan.getLeader().getName(), Clans.inactiveDays));
		}
		if (!member.isModerator() && hasActiveModerator(clan, now)) {
			throw new CommandException(Lang.getLang("takeover_moderators_start"));
		}
	}

	public static void start(ClanMember member) throws CommandException {
		checkCanStart(member);
		Clan clan = member.getClan();
		clan.setTakeover(new TakeoverVote(member.getUuid(), System.currentTimeMillis(), member.isModerator()));
		log(clan, "started by "+member.getName()+" to replace "+clan.getLeader().getName());
		if (getRunning(clan) == null) {
			return; //nobody else to ask
		}
		for (ClanMember cm : clan.getMembers()) {
			sendNotice(cm);
		}
	}

	public static void vote(ClanMember member, boolean aye) throws CommandException {
		Clan clan = member.getClan();
		TakeoverVote vote = getRunning(clan);
		if (vote == null) {
			throw new CommandException(Lang.getLang("takeover_none"));
		}
		if (member.getUuid().equals(vote.getCandidate())) {
			throw new CommandException(Lang.getLang("takeover_candidate_vote"));
		}
		if (!mayVote(vote, member)) {
			throw new CommandException(Lang.getLang(vote.isModeratorsOnly() ? "takeover_only_moderators" : "takeover_joined_later"));
		}
		Boolean before = vote.getVote(member.getUuid());
		if (before != null && before == aye) {
			throw new CommandException(Lang.getLang(aye ? "takeover_your_vote_yes" : "takeover_your_vote_no"));
		}
		vote.setVote(member.getUuid(), aye);
		log(clan, member.getName()+" voted "+(aye ? "aye" : "nay"));
		clan.clanMessage(String.format(Lang.getLang(aye ? "takeover_voted_yes" : "takeover_voted_no"),
				member.getName(), countAyes(clan, vote), votesNeeded(clan, vote)));
		getRunning(clan);
	}

	/** The vote of this clan after ending it if it is over, null if there is none. */
	public static TakeoverVote getRunning(Clan clan) {
		TakeoverVote vote = clan.getTakeover();
		if (vote == null) {
			return null;
		}
		ClanMember candidate = getCandidate(clan, vote);
		if (candidate == null) {
			clan.setTakeover(null);
			log(clan, "cancelled, the candidate left the clan");
			clan.clanMessage(Lang.getLang("takeover_candidate_left"));
			return null;
		}
		if (clan.getLeader().getLastSeen() >= vote.getStartedAt()) {
			clan.setTakeover(null);
			log(clan, "cancelled, the leader is back");
			clan.clanMessage(String.format(Lang.getLang("takeover_leader_back"), clan.getLeader().getName()));
			return null;
		}
		if (countAyes(clan, vote) < votesNeeded(clan, vote) && System.currentTimeMillis() < getEnd(vote)) {
			return vote;
		}
		finish(clan, vote, candidate);
		return null;
	}

	/** Whether this member takes part in a running vote. Moderators can't kick them then, or they could decide it that way. */
	public static boolean isVoter(ClanMember member) {
		TakeoverVote vote = getRunning(member.getClan());
		return vote != null && mayVote(vote, member);
	}

	/** Shows an online member the running vote of their clan and how to take part. */
	public static void sendNotice(ClanMember member) {
		Player player = Bukkit.getPlayer(member.getUuid());
		if (player == null) {
			return;
		}
		Clan clan = member.getClan();
		TakeoverVote vote = getRunning(clan);
		if (vote == null) {
			return;
		}
		String leader = clan.getLeader().getName();
		String candidate = getCandidate(clan, vote).getName();
		player.sendMessage(String.format(Lang.getLang("takeover_notice"), leader, Clans.inactiveDays, candidate));
		player.sendMessage(String.format(Lang.getLang(vote.isModeratorsOnly() ? "takeover_rules_moderators" : "takeover_rules_members"),
				countAyes(clan, vote), votesNeeded(clan, vote), formatTimeLeft(getEnd(vote) - System.currentTimeMillis())));
		player.sendMessage(String.format(Lang.getLang("takeover_rules_result"), leader));

		if (member.getUuid().equals(vote.getCandidate())) {
			player.sendMessage(Lang.getLang("takeover_you_candidate"));
			return;
		}
		if (!mayVote(vote, member)) {
			return;
		}
		Boolean cast = vote.getVote(member.getUuid());
		if (cast != null) {
			player.sendMessage(Lang.getLang(cast ? "takeover_your_vote_yes" : "takeover_your_vote_no"));
		}
		player.sendMessage(Component.textOfChildren(
				button("takeover_button_yes", "/clan takeover yes"),
				Component.text("  "),
				button("takeover_button_no", "/clan takeover no"),
				Component.text("  "),
				text(Lang.getLang("takeover_how_to_vote"))));
	}

	/** Explains the rules to a member who may start a vote, with a button that does it. */
	public static void sendStartConfirmation(Player player, ClanMember member) {
		Clan clan = member.getClan();
		TakeoverVote planned = new TakeoverVote(member.getUuid(), System.currentTimeMillis(), member.isModerator());
		boolean alone = votesNeeded(clan, planned) == 1;
		player.sendMessage(String.format(Lang.getLang(alone ? "takeover_confirm_alone" : "takeover_confirm"), clan.getLeader().getName(), Clans.takeoverVoteDays));
		player.sendMessage(Component.textOfChildren(
				button(alone ? "takeover_button_alone" : "takeover_button_start", "/clan takeover confirm"),
				Component.text("  "),
				text(Lang.getLang("takeover_how_to_start"))));
	}

	private static void checkAll() {
		for (Clan clan : new ArrayList<Clan>(Clans.getClans().values())) {
			getRunning(clan);
		}
	}

	private static void finish(Clan clan, TakeoverVote vote, ClanMember candidate) {
		clan.setTakeover(null);
		int ayes = countAyes(clan, vote);
		int needed = votesNeeded(clan, vote);
		if (ayes < needed) {
			log(clan, "failed with "+ayes+" of "+needed+" votes needed");
			clan.clanMessage(String.format(Lang.getLang("takeover_failed"), ayes, needed, clan.getLeader().getName()));
			return;
		}
		ClanMember oldLeader = clan.getLeader();
		candidate.setAsLeader();
		oldLeader.setModerator();
		log(clan, "passed with "+ayes+" of "+needed+" votes needed, leader "+oldLeader.getName()+" -> "+candidate.getName());
		clan.clanMessage(String.format(Lang.getLang("takeover_passed"), candidate.getName(), oldLeader.getName()));
		EzClans.plugin.saveSoon();
	}

	private static boolean hasActiveModerator(Clan clan, long at) {
		return clan.getMembers().stream().anyMatch(cm -> cm.isModerator() && cm.isActive(at));
	}

	/**
	 * Activity is measured at the start of the vote, so nobody drops out while it runs, and those who come back
	 * can still take part. People who joined after the start can't.
	 */
	private static boolean mayVote(TakeoverVote vote, ClanMember member) {
		return !member.isLeader()
				&& (member.isModerator() || !vote.isModeratorsOnly())
				&& member.getJoinDate().getTime() <= vote.getStartedAt()
				&& member.isActive(vote.getStartedAt());
	}

	private static List<ClanMember> getVoters(Clan clan, TakeoverVote vote) {
		return clan.getMembers().stream().filter(cm -> mayVote(vote, cm)).toList();
	}

	private static int countAyes(Clan clan, TakeoverVote vote) {
		return (int) getVoters(clan, vote).stream().filter(cm -> Boolean.TRUE.equals(vote.getVote(cm.getUuid()))).count();
	}

	private static int votesNeeded(Clan clan, TakeoverVote vote) {
		return getVoters(clan, vote).size()/2 + 1;
	}

	private static ClanMember getCandidate(Clan clan, TakeoverVote vote) {
		return clan.getMembers().stream()
				.filter(cm -> cm.getUuid().equals(vote.getCandidate()) && mayVote(vote, cm))
				.findAny().orElse(null);
	}

	private static long getEnd(TakeoverVote vote) {
		return vote.getStartedAt() + TimeUnit.DAYS.toMillis(Clans.takeoverVoteDays);
	}

	private static String formatTimeLeft(long millis) {
		long hours = TimeUnit.MILLISECONDS.toHours(millis);
		if (hours >= 24) {
			return String.format(Lang.getLang("takeover_time_days"), hours/24, hours%24);
		}
		return String.format(Lang.getLang("takeover_time_hours"), hours, TimeUnit.MILLISECONDS.toMinutes(millis)%60);
	}

	private static Component button(String langKey, String command) {
		return text(Lang.getLang(langKey))
				.clickEvent(ClickEvent.runCommand(command))
				.hoverEvent(HoverEvent.showText(Component.text(command)));
	}

	private static Component text(String legacy) {
		return LegacyComponentSerializer.legacySection().deserialize(legacy);
	}

	private static void log(Clan clan, String what) {
		EzClans.plugin.getLogger().info("Takeover vote in clan "+CommandManager.stripColor(clan.getName())+" ("+clan.getId()+"): "+what);
	}
}
