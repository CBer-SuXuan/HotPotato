package me.suxuan.hotpotato.manager;

import me.suxuan.hotpotato.model.ArenaGame;
import me.suxuan.hotpotato.model.GameState;
import me.suxuan.hotpotato.model.QueueArena;
import me.suxuan.hotpotato.model.QueueState;
import me.suxuan.hotpotato.util.Text;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class GameBossBarManager {
	private final GameManager gameManager;
	private final Map<UUID, BossBar> bars = new HashMap<>();

	public GameBossBarManager(GameManager gameManager) {
		this.gameManager = gameManager;
	}

	public void applyQueue(Player player, QueueArena queue) {
		BossBar bar = bar(player);
		bar.name(queueTitle(queue));
		bar.color(queue.state() == QueueState.STARTING ? BossBar.Color.YELLOW : BossBar.Color.BLUE);
		bar.overlay(BossBar.Overlay.PROGRESS);
		bar.progress(queueProgress(queue));
		player.showBossBar(bar);
	}

	public void updateQueue(QueueArena queue) {
		for (UUID uuid : queue.players()) {
			Player player = Bukkit.getPlayer(uuid);
			if (player != null) applyQueue(player, queue);
		}
	}

	public void applyGame(Player player, ArenaGame game) {
		BossBar bar = bar(player);
		bar.name(gameTitle(player, game));
		bar.color(gameColor(player, game));
		bar.overlay(BossBar.Overlay.PROGRESS);
		bar.progress(gameProgress(game));
		player.showBossBar(bar);
	}

	public void updateGame(ArenaGame game) {
		for (UUID uuid : game.players()) {
			Player player = Bukkit.getPlayer(uuid);
			if (player != null) applyGame(player, game);
		}
	}

	public void clear(Player player) {
		BossBar bar = bars.remove(player.getUniqueId());
		if (bar != null) player.hideBossBar(bar);
	}

	private BossBar bar(Player player) {
		return bars.computeIfAbsent(player.getUniqueId(), ignored -> BossBar.bossBar(Component.empty(), 1.0F, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS));
	}

	private Component queueTitle(QueueArena queue) {
		if (queue.state() == QueueState.STARTING && queue.countdownLeft() >= 0) {
			return Text.mm("<gold>烫手山芋 <gray>| <yellow>" + queue.countdownLeft() + " 秒后开始 <gray>| <green>" + queue.players().size() + "/" + gameManager.maxPlayers());
		}
		int need = Math.max(0, gameManager.minPlayers() - queue.players().size());
		String status = need > 0 ? "<red>还需 " + need + " 人" : "<yellow>等待开局";
		return Text.mm("<gold>烫手山芋 <gray>| <blue>等待中 <gray>| <green>" + queue.players().size() + "/" + gameManager.maxPlayers() + " <gray>| " + status);
	}

	private float queueProgress(QueueArena queue) {
		if (queue.state() == QueueState.STARTING && queue.countdownLeft() >= 0) {
			int total = queue.quickCountdown() ? Math.max(1, gameManager.quickStartPlayers()) : Math.max(1, 60);
			return clamp(queue.countdownLeft() / (float) total);
		}
		return clamp(queue.players().size() / (float) Math.max(1, gameManager.maxPlayers()));
	}

	private Component gameTitle(Player player, ArenaGame game) {
		String holderName = holderName(game);
		int fuse = Math.max(0, game.potatoFuseLeftSeconds());
		int alive = game.alivePlayers().size();
		int total = game.players().size();
		int score = gameManager.scoreManager() == null ? 0 : gameManager.scoreManager().totalScore(game, player.getUniqueId());
		if (!game.alivePlayers().contains(player.getUniqueId())) {
			return Text.mm("<gray>旁观中 <dark_gray>| <red>山芋: " + holderName + " <dark_gray>| <white>存活: " + alive + "/" + total);
		}
		if (game.isHolder(player.getUniqueId())) {
			return Text.mm("<red><bold>你拿着山芋！</bold> <yellow>" + fuse + "s 后爆炸 <gray>| <white>快攻击别人传出去！");
		}
		return Text.mm("<gold>山芋: <red>" + holderName + " <gray>| <yellow>爆炸: " + fuse + "s <gray>| <green>存活: " + alive + "/" + total + " <gray>| <aqua>得分: " + score);
	}

	private BossBar.Color gameColor(Player player, ArenaGame game) {
		if (game.potatoFuseLeftSeconds() <= 5 && game.potatoHolder() != null) return BossBar.Color.RED;
		if (!game.alivePlayers().contains(player.getUniqueId())) return BossBar.Color.WHITE;
		if (game.isHolder(player.getUniqueId())) return BossBar.Color.RED;
		return BossBar.Color.GREEN;
	}

	private float gameProgress(ArenaGame game) {
		if (game.potatoHolder() == null) return 1.0F;
		int eliminated = Math.max(0, game.players().size() - game.alivePlayers().size());
		int totalFuse = Math.max(1, game.mapConfig().potatoSettings().fuseForRound(eliminated));
		return clamp(game.potatoFuseLeftSeconds() / (float) totalFuse);
	}

	private String holderName(ArenaGame game) {
		UUID holder = game.potatoHolder();
		if (holder == null) return "无";
		Player player = Bukkit.getPlayer(holder);
		return player == null ? "未知" : player.getName();
	}

	private float clamp(float value) {
		return Math.max(0.0F, Math.min(1.0F, value));
	}
}
