package me.suxuan.hotpotato.command;

import me.suxuan.hotpotato.config.PluginConfig;
import me.suxuan.hotpotato.manager.GameManager;
import me.suxuan.hotpotato.model.ArenaGame;
import me.suxuan.hotpotato.model.QueueArena;
import me.suxuan.hotpotato.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public final class HotPotatoCommand implements CommandExecutor, TabCompleter {
	private final GameManager gameManager;
	private final ConfigReloader configReloader;

	public HotPotatoCommand(GameManager gameManager, ConfigReloader configReloader) {
		this.gameManager = gameManager;
		this.configReloader = configReloader;
	}

	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
		if (args.length == 0) {
			sender.sendMessage(Text.mm("<yellow>用法: /" + label + " <join|forcestart|leave|stop|reload|status>"));
			return true;
		}
		switch (args[0].toLowerCase()) {
			case "join" -> {
				if (!requireAdmin(sender)) return true;
				if (!(sender instanceof Player player)) {
					sender.sendMessage(Text.mm("<red>只有玩家可以加入匹配"));
					return true;
				}
				gameManager.joinQueue(player);
				sender.sendMessage(Text.mm("<green>已尝试加入匹配"));
			}
			case "forcestart" -> {
				if (!requireAdmin(sender)) return true;
				QueueArena queue = null;
				if (sender instanceof Player player) queue = gameManager.queueOf(player).orElse(null);
				if (queue == null && !gameManager.queues().isEmpty()) queue = gameManager.queues().getFirst();
				if (queue == null) sender.sendMessage(Text.mm("<red>没有可开始的 queue"));
				else {
					gameManager.startQueueCountdown(queue, true);
					sender.sendMessage(Text.mm("<green>已强制开始 queue 倒计时"));
				}
			}
			case "leave" -> {
				if (!requireAdmin(sender)) return true;
				if (!(sender instanceof Player player)) {
					sender.sendMessage(Text.mm("<red>只有玩家可以离开匹配队列"));
					return true;
				}
				if (gameManager.leaveQueue(player)) {
					sender.sendMessage(Text.mm("<green>已离开当前匹配队列"));
				} else if (gameManager.leaveCurrentGameToQueue(player)) {
					sender.sendMessage(Text.mm("<green>已离开当前游戏并返回匹配"));
				} else {
					sender.sendMessage(Text.mm("<red>你当前不在匹配队列或游戏中"));
				}
			}
			case "stop" -> {
				if (!requireAdmin(sender)) return true;
				gameManager.stopAll();
				sender.sendMessage(Text.mm("<green>已停止所有 queue 和游戏"));
			}
			case "reload" -> {
				if (!requireAdmin(sender)) return true;
				PluginConfig config = configReloader.reload();
				gameManager.updateConfig(config);
				sender.sendMessage(Text.mm("<green>配置已重载，地图数量: " + config.maps().size()));
			}
			case "status" -> sendStatus(sender);
			default -> sender.sendMessage(Text.mm("<red>未知子命令"));
		}
		return true;
	}

	private void sendStatus(CommandSender sender) {
		sender.sendMessage(Text.mm("<aqua>Queue 数量: " + gameManager.queues().size()));
		for (QueueArena queue : gameManager.queues()) {
			sender.sendMessage(Text.mm("<gray>- " + queue.id() + " " + queue.state() + " " + queue.players().size() + "人"));
		}
		sender.sendMessage(Text.mm("<aqua>游戏数量: " + gameManager.games().size()));
		for (ArenaGame game : gameManager.games()) {
			String holder = game.potatoHolder() == null ? "无" : game.potatoHolder().toString();
			sender.sendMessage(Text.mm("<gray>- " + game.id() + " 地图=" + game.mapConfig().id() + " " + game.state() + " " + game.players().size() + "人 存活=" + game.alivePlayers().size() + " 山芋=" + holder + " 倒计时=" + game.potatoFuseLeftSeconds()));
		}
	}

	private boolean requireAdmin(CommandSender sender) {
		if (sender.hasPermission("hotpotato.admin")) return true;
		sender.sendMessage(Text.mm("<red>你没有权限"));
		return false;
	}

	@Override
	public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
		if (!sender.hasPermission("hotpotato.admin")) return List.of();
		if (args.length == 1) {
			List<String> result = new ArrayList<>();
			for (String sub : List.of("join", "forcestart", "leave", "stop", "reload", "status")) {
				if (sub.startsWith(args[0].toLowerCase())) result.add(sub);
			}
			return result;
		}
		return List.of();
	}

	@FunctionalInterface
	public interface ConfigReloader {
		PluginConfig reload();
	}
}
