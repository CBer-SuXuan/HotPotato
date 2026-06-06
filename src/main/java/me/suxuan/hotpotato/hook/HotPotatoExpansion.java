package me.suxuan.hotpotato.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.suxuan.hotpotato.manager.GameManager;
import me.suxuan.hotpotato.model.ArenaGame;
import me.suxuan.hotpotato.model.QueueArena;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;
import java.util.UUID;

public final class HotPotatoExpansion extends PlaceholderExpansion {
	private final GameManager gameManager;

	public HotPotatoExpansion(GameManager gameManager) {
		this.gameManager = gameManager;
	}

	@Override
	public @NotNull String getIdentifier() {
		return "hotpotato";
	}

	@Override
	public @NotNull String getAuthor() {
		return "SuXuan_Dev";
	}

	@Override
	public @NotNull String getVersion() {
		return "1.0";
	}

	@Override
	public boolean persist() {
		return true;
	}

	@Override
	public String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
		if (!(offlinePlayer instanceof Player player)) return "";
		Optional<ArenaGame> gameOptional = gameManager.gameOf(player);
		Optional<QueueArena> queueOptional = gameManager.queueOf(player);
		ArenaGame game = gameOptional.orElse(null);
		QueueArena queue = queueOptional.orElse(null);
		boolean eliminated = game != null && !game.alivePlayers().contains(player.getUniqueId());
		String key = params.toLowerCase();

		return switch (key) {
			case "area_type" -> game != null ? "game" : queue != null ? "queue" : "none";
			case "area_id" -> game != null ? game.id() : queue != null ? queue.id() : "";
			case "map" -> game != null ? game.mapConfig().id() : queue != null ? "queue" : "";
			case "role" -> eliminated ? "spectator" : game != null && game.isHolder(player.getUniqueId()) ? "holder" : game != null ? "runner" : queue != null ? "queue" : "none";
			case "holder" -> holderName(game);
			case "fuse" -> game != null ? String.valueOf(Math.max(0, game.potatoFuseLeftSeconds())) : "0";
			case "alive" -> game != null ? String.valueOf(game.alivePlayers().size()) : "0";
			case "players" -> game != null ? String.valueOf(game.players().size()) : queue != null ? String.valueOf(queue.players().size()) : "0";
			case "queue_players" -> queue != null ? String.valueOf(queue.players().size()) : "0";
			case "max_players" -> String.valueOf(gameManager.maxPlayers());
			case "min_players" -> String.valueOf(gameManager.minPlayers());
			case "tab_prefix" -> eliminated ? "<gray>[已淘汰] " : game != null && game.isHolder(player.getUniqueId()) ? "<red>[山芋] " : game != null ? "<green>[存活] " : queue != null ? "<gray>[等待中] " : "";
			case "tab_name" -> (eliminated ? "<gray>" : game != null && game.isHolder(player.getUniqueId()) ? "<red>" : game != null ? "<green>" : queue != null ? "<gray>" : "<white>") + player.getName();
			default -> "";
		};
	}

	private String holderName(ArenaGame game) {
		if (game == null || game.potatoHolder() == null) return "";
		UUID holder = game.potatoHolder();
		Player player = Bukkit.getPlayer(holder);
		return player == null ? holder.toString() : player.getName();
	}
}
