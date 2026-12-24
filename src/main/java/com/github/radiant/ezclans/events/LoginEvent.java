package com.github.radiant.ezclans.events;

import com.github.radiant.ezclans.EzClans;
import com.github.radiant.ezclans.core.ClanMember;
import com.github.radiant.ezclans.core.Clans;
import com.github.radiant.ezclans.core.Takeovers;
import com.github.radiant.ezclans.lang.Lang;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class LoginEvent implements Listener {
    @EventHandler
    public void playerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        ClanMember member = Clans.getMember(player.getUniqueId());
        if (member == null) {
            return;
        }
        member.setName(player.getName());
        long now = System.currentTimeMillis();
        boolean returned = !member.isActive(now);
        member.setLastSeen(now);
        if (returned) {
            //a leader who is back must not count as absent after a crash
            EzClans.plugin.saveSoon();
        }
        Bukkit.getScheduler().runTaskLater(EzClans.plugin, () -> {
            //may have left the server or the clan meanwhile
            ClanMember current = Clans.getMember(player.getUniqueId());
            if (current == null || !player.isOnline()) {
                return;
            }
            String message = current.getClan().getLoginMessage();
            if (!message.isEmpty()) {
                player.sendMessage(Lang.colorString("&f["+current.getClan().getTag()+"&f]:&r "+message));
            }
            Takeovers.sendNotice(current);
        }, 30);
    }

    @EventHandler
    public void playerQuit(PlayerQuitEvent event) {
        ClanMember member = Clans.getMember(event.getPlayer().getUniqueId());
        if (member != null) {
            member.setLastSeen(System.currentTimeMillis());
        }
    }
}
