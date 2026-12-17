package com.example.opguard;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class OpGuard extends JavaPlugin implements Listener, TabExecutor {

    private static final Pattern OP_CMD =
            Pattern.compile("^/?(?:minecraft:)?op\\s+(\\S+)", Pattern.CASE_INSENSITIVE);

    private final Set<String> allowed = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadAllowed();

        Bukkit.getPluginManager().registerEvents(this, this);
        getCommand("opguard").setExecutor(this);
        getCommand("opguard").setTabCompleter(this);

        long interval = Math.max(5, getConfig().getLong("check-interval-ticks", 20));
        Bukkit.getScheduler().runTaskTimer(this, this::enforce, 20L, interval);
    }

    private void loadAllowed() {
        reloadConfig();
        allowed.clear();
        for (String s : getConfig().getStringList("allowed-ops")) {
            if (!s.isBlank()) allowed.add(s.trim().toLowerCase());
        }
        if (allowed.isEmpty()) {
            getLogger().warning("La lista 'allowed-ops' esta vacia: NO se quitara ningun OP. "
                    + "Usa /opguard add <nombre> desde la consola.");
        } else {
            getLogger().info(allowed.size() + " operador(es) autorizado(s) cargado(s).");
        }
    }

    private boolean isAllowed(OfflinePlayer p) {
        if (allowed.contains(p.getUniqueId().toString().toLowerCase())) return true;
        return p.getName() != null && allowed.contains(p.getName().toLowerCase());
    }

    private boolean isNameAllowed(String name) {
        if (allowed.contains(name.toLowerCase())) return true;
        OfflinePlayer p = Bukkit.getOfflinePlayer(name);
        return allowed.contains(p.getUniqueId().toString().toLowerCase());
    }

    private void enforce() {
        if (allowed.isEmpty()) return;

        for (OfflinePlayer p : new ArrayList<>(Bukkit.getOperators())) {
            if (isAllowed(p)) continue;

            p.setOp(false);
            String name = p.getName() != null ? p.getName() : p.getUniqueId().toString();
            getLogger().warning("OP removido a '" + name + "' (no esta en allowed-ops).");

            Player online = p.getPlayer();
            if (online != null) {
                online.sendMessage(ChatColor.RED + "Tu OP fue removido: no estas autorizado.");
            }
            for (Player staff : Bukkit.getOnlinePlayers()) {
                if (staff.isOp() && isAllowed(staff)) {
                    staff.sendMessage(ChatColor.RED + "[OpGuard] Se removio el OP de " + name);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        enforce();
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent e) {
        if (blockOp(e.getMessage(), e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onConsoleCommand(ServerCommandEvent e) {
        if (blockOp(e.getCommand(), e.getSender())) e.setCancelled(true);
    }

    private boolean blockOp(String command, CommandSender sender) {
        if (allowed.isEmpty()) return false;
        Matcher m = OP_CMD.matcher(command);
        if (!m.find()) return false;

        String target = m.group(1);
        if (isNameAllowed(target)) return false;

        sender.sendMessage(ChatColor.RED + target + " no esta en la lista de OpGuard. "
                + "Agregalo desde la consola con /opguard add " + target);
        getLogger().warning(sender.getName() + " intento dar OP a '" + target + "' (bloqueado).");
        return true;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        boolean console = sender instanceof ConsoleCommandSender;
        boolean authorized = console || (sender instanceof Player p && isAllowed(p));
        if (!authorized) {
            sender.sendMessage(ChatColor.RED + "No tienes permiso.");
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(ChatColor.YELLOW + "Uso: /" + label + " <list|add|remove|reload>");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "list" -> sender.sendMessage(ChatColor.GOLD + "Autorizados: "
                    + ChatColor.WHITE + String.join(", ", getConfig().getStringList("allowed-ops")));

            case "reload" -> {
                loadAllowed();
                enforce();
                sender.sendMessage(ChatColor.GREEN + "Lista recargada.");
            }

            case "add", "remove" -> {
                if (!console && !getConfig().getBoolean("allow-ingame-edit", false)) {
                    sender.sendMessage(ChatColor.RED + "Solo se puede desde la consola.");
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(ChatColor.RED + "Falta el nombre del jugador.");
                    return true;
                }
                List<String> list = new ArrayList<>(getConfig().getStringList("allowed-ops"));
                String target = args[1];

                if (args[0].equalsIgnoreCase("add")) {
                    if (list.stream().noneMatch(s -> s.equalsIgnoreCase(target))) list.add(target);
                    sender.sendMessage(ChatColor.GREEN + target + " agregado.");
                } else {
                    list.removeIf(s -> s.equalsIgnoreCase(target));
                    sender.sendMessage(ChatColor.GREEN + target + " eliminado.");
                }
                getConfig().set("allowed-ops", list);
                saveConfig();
                loadAllowed();
                enforce();
            }

            default -> sender.sendMessage(ChatColor.RED + "Subcomando desconocido.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) return List.of("list", "add", "remove", "reload");
        if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
            return getConfig().getStringList("allowed-ops");
        }
        return Collections.emptyList();
    }
          }
