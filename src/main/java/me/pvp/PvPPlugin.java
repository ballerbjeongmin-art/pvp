package me.pvp;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class PvPPlugin extends JavaPlugin implements Listener {
    private final Map<UUID, Long> combatUntil = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private boolean enabledFor(Player p) {
        return getConfig().getBoolean("players." + p.getUniqueId(), getConfig().getBoolean("default-pvp"));
    }

    private long secondsLeft(Player p) {
        long ms = combatUntil.getOrDefault(p.getUniqueId(), 0L) - System.currentTimeMillis();
        return ms <= 0 ? 0 : (ms + 999) / 1000;
    }

    private static void msg(Player p, String text) {
        p.sendMessage(ChatColor.RED + "[PvP] " + ChatColor.WHITE + text);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return true;
        }
        long left = secondsLeft(p);
        if (left > 0) {
            msg(p, "You're in combat! Wait " + left + "s.");
            return true;
        }
        boolean on;
        if (args.length == 0) on = !enabledFor(p);
        else if (args[0].equalsIgnoreCase("on")) on = true;
        else if (args[0].equalsIgnoreCase("off")) on = false;
        else return false;
        getConfig().set("players." + p.getUniqueId(), on);
        saveConfig();
        msg(p, "Your PvP is now " + (on ? "ON" : "OFF") + ".");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 ? List.of("on", "off") : List.of();
    }

    private static Player attacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player a = attacker(e.getDamager());
        if (a == null || a.equals(victim)) return;
        if (!enabledFor(a)) {
            e.setCancelled(true);
            msg(a, "Your PvP is off.");
        } else if (!enabledFor(victim)) {
            e.setCancelled(true);
            msg(a, victim.getName() + " has PvP off.");
        }
    }

    /** Runs last, so hits blocked by this or another plugin don't start combat. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player a = attacker(e.getDamager());
        if (a == null || a.equals(victim)) return;
        long until = System.currentTimeMillis() + getConfig().getLong("combat-seconds") * 1000;
        for (Player p : List.of(a, victim)) {
            if (secondsLeft(p) == 0) msg(p, "You're now in combat.");
            combatUntil.put(p.getUniqueId(), until);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        combatUntil.remove(e.getEntity().getUniqueId());
    }
}
