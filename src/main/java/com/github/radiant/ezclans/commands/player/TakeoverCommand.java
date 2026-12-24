package com.github.radiant.ezclans.commands.player;

import java.util.Locale;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.github.radiant.ezclans.EzClans;
import com.github.radiant.ezclans.commands.ACommand;
import com.github.radiant.ezclans.commands.CommandException;
import com.github.radiant.ezclans.core.Clan;
import com.github.radiant.ezclans.core.ClanMember;
import com.github.radiant.ezclans.core.Clans;
import com.github.radiant.ezclans.core.Takeovers;
import com.github.radiant.ezclans.lang.Lang;

public class TakeoverCommand extends ACommand {

	public TakeoverCommand(CommandSender sender, String[] args, EzClans plugin) {
		super(sender, args, plugin);
	}

	@Override
	public boolean execute() throws Exception {
		if (!(sender instanceof Player p)) {
			throw new CommandException(Lang.getLang("must_be_player"));
		}
		ClanMember member = Clans.getMember(p.getUniqueId());
		if (member == null) {
			throw new CommandException(Lang.getLang("not_in_clan"));
		}
		Clan clan = member.getClan();
		if (clan.getTakeover() != null && Takeovers.getRunning(clan) == null) {
			return false; //it has just ended, and the clan was told how
		}
		String action = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
		switch (action) {
		case "yes", "за":
			Takeovers.vote(member, true);
			break;
		case "no", "против":
			Takeovers.vote(member, false);
			break;
		case "", "confirm":
			if (clan.getTakeover() != null) {
				Takeovers.sendNotice(member);
			}
			else if (action.isEmpty()) {
				Takeovers.checkCanStart(member);
				Takeovers.sendStartConfirmation(p, member);
			}
			else {
				Takeovers.start(member);
			}
			break;
		default:
			throw new CommandException(Lang.getLang("takeover_usage"));
		}
		return false;
	}

	@Override
	public boolean executeAsync() throws CommandException {
		return false;
	}

}
