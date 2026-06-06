package me.suxuan.hotpotato.manager;

import me.suxuan.hotpotato.config.MapConfig;
import me.suxuan.hotpotato.config.PluginConfig;
import me.suxuan.hotpotato.listener.PlayerLifecycleListener;
import me.suxuan.hotpotato.model.ArenaGame;
import me.suxuan.hotpotato.model.GameState;
import me.suxuan.hotpotato.model.QueueArena;
import me.suxuan.hotpotato.model.QueueState;
import me.suxuan.hotpotato.util.PlayerUtil;
import me.suxuan.hotpotato.util.Text;
import me.suxuan.slimearena.api.ArenaManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;

import java.time.Duration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class GameManager {
	public static final int LEAVE_GAME_SLOT = 8;

	private final JavaPlugin plugin;
	private final ArenaManager arenaManager;
	private final NamespacedKey leaveGameKey;
	private PotatoManager potatoManager;
	private GameBossBarManager bossBarManager;
	private GameScoreManager scoreManager;
	private PluginConfig config;
	private final List<QueueArena> queues = new ArrayList<>();
	private final Map<String, ArenaGame> gamesByWorldName = new HashMap<>();
	private final Map<UUID, QueueArena> playerQueues = new HashMap<>();
	private final Map<UUID, ArenaGame> playerGames = new HashMap<>();
	private final Random random = new Random();
	private boolean creatingQueue;
	private CompletableFuture<QueueArena> pendingQueueCreation;
	private int positionCheckTaskId = -1;

	public GameManager(@NotNull JavaPlugin plugin, @NotNull ArenaManager arenaManager, @NotNull PluginConfig config) {
		this.plugin = plugin;
		this.arenaManager = arenaManager;
		this.config = config;
		this.leaveGameKey = new NamespacedKey(plugin, "leave_game");
	}

	public void setPotatoManager(@NotNull PotatoManager potatoManager) { this.potatoManager = potatoManager; }
	public void setBossBarManager(@NotNull GameBossBarManager bossBarManager) { this.bossBarManager = bossBarManager; }
	public void setScoreManager(@NotNull GameScoreManager scoreManager) { this.scoreManager = scoreManager; }
	public PotatoManager potatoManager() { return potatoManager; }
	public GameBossBarManager bossBarManager() { return bossBarManager; }
	public GameScoreManager scoreManager() { return scoreManager; }

	public void startPositionChecks() {
		if (positionCheckTaskId != -1) return;
		positionCheckTaskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(plugin, this::checkPlayerPositions, 20L, 5L);
	}

	public void stopPositionChecks() {
		if (positionCheckTaskId != -1) {
			Bukkit.getScheduler().cancelTask(positionCheckTaskId);
			positionCheckTaskId = -1;
		}
	}

	private void checkPlayerPositions() {
		for (ArenaGame game : new ArrayList<>(gamesByWorldName.values())) {
			if (game.state() != GameState.RUNNING) continue;
			for (UUID uuid : new ArrayList<>(game.alivePlayers())) {
				Player player = Bukkit.getPlayer(uuid);
				if (player == null || !player.isOnline() || !player.getWorld().equals(game.world())) {
					game.alivePlayers().remove(uuid);
				}
			}
			checkWin(game);
		}
	}

	public void updateConfig(@NotNull PluginConfig config) {
		this.config = config;
		if (scoreManager != null) scoreManager.updateSettings(config.scoreSettings());
	}

	public CompletableFuture<QueueArena> createQueue() {
		if (creatingQueue && pendingQueueCreation != null) return pendingQueueCreation;
		creatingQueue = true;
		String id = "hp_queue_" + System.currentTimeMillis();
		CompletableFuture<QueueArena> future = new CompletableFuture<>();
		pendingQueueCreation = future;
		arenaManager.createArenaAsync(config.queueTemplateWorld(), id).whenComplete((world, throwable) -> Bukkit.getScheduler().runTask(plugin, () -> {
			creatingQueue = false;
			pendingQueueCreation = null;
			if (throwable != null) {
				future.completeExceptionally(throwable);
				return;
			}
			QueueArena queue = new QueueArena(id, world);
			queues.add(queue);
			future.complete(queue);
		}));
		return future;
	}

	public void joinQueue(Player player) {
		if (playerGames.containsKey(player.getUniqueId()) || playerQueues.containsKey(player.getUniqueId())) return;
		QueueArena queue = findJoinableQueue();
		if (queue != null) {
			addToQueue(player, queue);
			return;
		}
		createQueue().whenComplete((created, throwable) -> Bukkit.getScheduler().runTask(plugin, () -> {
			if (!player.isOnline()) return;
			if (throwable != null) {
				plugin.getLogger().severe("创建 queue 失败: " + throwable.getMessage());
				player.sendMessage(Text.mm("<red>匹配地图创建失败，正在重试..."));
				Bukkit.getScheduler().runTaskLater(plugin, () -> joinQueue(player), 40L);
				return;
			}
			QueueArena available = findJoinableQueue();
			addToQueue(player, available == null ? created : available);
		}));
	}

	private QueueArena findJoinableQueue() {
		for (QueueArena queue : queues) {
			if ((queue.state() == QueueState.WAITING || queue.state() == QueueState.STARTING) && queue.players().size() < config.maxPlayers()) return queue;
		}
		return null;
	}

	public boolean leaveCurrentGameToQueue(Player player) {
		UUID uuid = player.getUniqueId();
		ArenaGame game = playerGames.remove(uuid);
		if (game == null) return false;
		game.players().remove(uuid);
		game.alivePlayers().remove(uuid);
		if (game.isHolder(uuid) && potatoManager != null) potatoManager.scheduleNextRound(game);
		if (bossBarManager != null) bossBarManager.clear(player);
		restoreVisibilityFor(player);
		updateGameVisibility(game);
		player.getInventory().clear();
		PlayerLifecycleListener.resetPlayerState(player);
		PlayerUtil.healToMax(player);
		player.setGameMode(GameMode.ADVENTURE);
		joinQueue(player);
		if (bossBarManager != null) bossBarManager.updateGame(game);
		checkWin(game);
		return true;
	}

	public boolean leaveQueue(Player player) {
		UUID uuid = player.getUniqueId();
		QueueArena queue = playerQueues.remove(uuid);
		if (queue == null) return false;
		queue.players().remove(uuid);
		if (bossBarManager != null) bossBarManager.clear(player);
		player.getInventory().clear();
		PlayerLifecycleListener.resetPlayerState(player);
		player.setGameMode(player.isOp() ? GameMode.CREATIVE : GameMode.ADVENTURE);
		World mainWorld = Bukkit.getWorld("world");
		if (mainWorld == null) mainWorld = Bukkit.getWorlds().getFirst();
		player.teleportAsync(mainWorld.getSpawnLocation());
		broadcastQueue(queue, Text.mm("<yellow>" + player.getName() + " 离开了匹配"));
		if (queue.players().isEmpty()) cleanupQueue(queue, true);
		else if (bossBarManager != null) bossBarManager.updateQueue(queue);
		return true;
	}

	private void addToQueue(Player player, QueueArena queue) {
		if (!player.isOnline()) return;
		queue.players().add(player.getUniqueId());
		playerQueues.put(player.getUniqueId(), queue);
		player.getInventory().clear();
		PlayerLifecycleListener.resetPlayerState(player);
		PlayerUtil.healToMax(player);
		player.setGameMode(GameMode.ADVENTURE);
		player.teleportAsync(withWorld(config.queueSpawn(), queue.world()));
		if (bossBarManager != null) bossBarManager.updateQueue(queue);
		broadcastQueue(queue, Text.mm("<yellow>" + player.getName() + " 加入匹配 (" + queue.players().size() + "/" + config.maxPlayers() + ")"));
		if (queue.players().size() >= config.minPlayers() && queue.state() == QueueState.WAITING) startQueueCountdown(queue, false);
	}

	public void startQueueCountdown(QueueArena queue, boolean force) {
		if (queue == null || queue.state() == QueueState.CLOSED) return;
		if (queue.countdownTaskId() != -1) {
			if (!force) return;
			Bukkit.getScheduler().cancelTask(queue.countdownTaskId());
			queue.countdownTaskId(-1);
		}
		queue.state(QueueState.STARTING);
		queue.quickCountdown(force);
		queue.countdownLeft(force ? 3 : config.longCountdownSeconds());
		int taskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(plugin, () -> {
			if (!queues.contains(queue) || queue.state() == QueueState.CLOSED) return;
			if (!force && queue.players().size() < config.minPlayers()) {
				queue.state(QueueState.WAITING);
				queue.quickCountdown(false);
				queue.countdownLeft(-1);
				Bukkit.getScheduler().cancelTask(queue.countdownTaskId());
				queue.countdownTaskId(-1);
				if (bossBarManager != null) bossBarManager.updateQueue(queue);
				broadcastQueue(queue, Text.mm("<red>人数不足，倒计时取消"));
				return;
			}
			if (!queue.quickCountdown() && queue.players().size() >= config.quickStartPlayers()) {
				queue.quickCountdown(true);
				queue.countdownLeft(Math.min(queue.countdownLeft(), config.quickCountdownSeconds()));
				broadcastQueue(queue, Text.mm("<green>人数已达到快速开局条件，进入快速倒计时！"));
			}
			if (queue.players().size() >= config.maxPlayers()) {
				queue.quickCountdown(true);
				queue.countdownLeft(Math.min(queue.countdownLeft(), 3));
			}
			if (queue.countdownLeft() <= 0) {
				Bukkit.getScheduler().cancelTask(queue.countdownTaskId());
				queue.countdownTaskId(-1);
				launchGameFromQueue(queue);
				return;
			}
			if (bossBarManager != null) bossBarManager.updateQueue(queue);
			int seconds = queue.countdownLeft();
			if (seconds == 3 || seconds == 2 || seconds == 1 || seconds % 5 == 0) showQueueTitle(queue, "<yellow>" + seconds, "<gold>烫手山芋即将开始", 0, 25, 5);
			queue.countdownLeft(seconds - 1);
		}, 0L, 20L);
		queue.countdownTaskId(taskId);
	}

	private void launchGameFromQueue(QueueArena queue) {
		if (queue.state() == QueueState.CLOSED) return;
		queue.state(QueueState.CLOSED);
		MapConfig mapConfig = selectRandomMap();
		String gameId = "hp_game_" + mapConfig.id() + "_" + System.currentTimeMillis();
		broadcastQueue(queue, Text.mm("<aqua>已选择地图 " + mapConfig.id() + "，正在创建游戏世界..."));
		arenaManager.createArenaAsync(mapConfig.templateWorld(), gameId).whenComplete((world, throwable) -> Bukkit.getScheduler().runTask(plugin, () -> {
			if (throwable != null) {
				plugin.getLogger().severe("创建游戏地图失败: " + throwable.getMessage());
				List<UUID> fallbackPlayers = new ArrayList<>(queue.players());
				cleanupQueue(queue, false);
				for (UUID uuid : fallbackPlayers) {
					Player player = Bukkit.getPlayer(uuid);
					if (player != null) joinQueue(player);
				}
				return;
			}
			ArenaGame game = new ArenaGame(gameId, world, mapConfig);
			gamesByWorldName.put(world.getName(), game);
			List<UUID> players = new ArrayList<>(queue.players());
			for (UUID uuid : players) {
				playerQueues.remove(uuid);
				game.players().add(uuid);
				playerGames.put(uuid, game);
			}
			cleanupQueue(queue, false);
			beginRunning(game);
			Bukkit.getScheduler().runTaskLater(plugin, () -> arenaManager.discardArenaAsync(queue.world(), game.world().getSpawnLocation()).whenComplete((v, unloadThrowable) -> {
				if (unloadThrowable != null) plugin.getLogger().warning("卸载 queue 世界失败: " + unloadThrowable.getMessage());
			}), 60L);
		}));
	}

	private MapConfig selectRandomMap() {
		int total = config.maps().stream().mapToInt(MapConfig::weight).sum();
		int value = random.nextInt(Math.max(1, total));
		for (MapConfig map : config.maps()) {
			value -= map.weight();
			if (value < 0) return map;
		}
		return config.maps().getFirst();
	}

	private void beginRunning(ArenaGame game) {
		List<UUID> shuffled = new ArrayList<>(game.players());
		Collections.shuffle(shuffled);
		game.alivePlayers().clear();
		for (int i = 0; i < shuffled.size(); i++) {
			UUID uuid = shuffled.get(i);
			game.alivePlayers().add(uuid);
			Player player = Bukkit.getPlayer(uuid);
			if (player != null) preparePlayer(player, game, i, shuffled.size());
		}
		game.state(GameState.RUNNING);
		if (scoreManager != null) scoreManager.startSession(game);
		if (bossBarManager != null) bossBarManager.updateGame(game);
		updateGameVisibility(game);
		broadcastGame(game, Text.mm("<green>游戏开始！地图: " + game.mapConfig().displayName()));
		showGameTitle(game, "<green>游戏开始", "<white>不要拿到烫手山芋！", 5, 40, 10);
		if (potatoManager != null) Bukkit.getScheduler().runTaskLater(plugin, () -> potatoManager.startFirstRound(game), 40L);
	}

	private void preparePlayer(Player player, ArenaGame game, int index, int totalPlayers) {
		player.getInventory().clear();
		PlayerLifecycleListener.resetPlayerState(player);
		player.setGameMode(GameMode.SURVIVAL);
		PlayerUtil.healToMax(player);
		player.setFoodLevel(20);
		player.setSaturation(20.0F);
		Location spawn = circularSpawn(game, index, totalPlayers);
		player.teleportAsync(spawn);
		player.sendMessage(Text.mm("<yellow>你已进入烫手山芋混战，远离持有者！"));
	}

	private Location circularSpawn(ArenaGame game, int index, int totalPlayers) {
		Location center = withWorld(game.mapConfig().spawnCenter(), game.world());
		double angle = (Math.PI * 2.0D * index) / Math.max(1, totalPlayers);
		double x = center.getX() + Math.cos(angle) * game.mapConfig().spawnRadius();
		double z = center.getZ() + Math.sin(angle) * game.mapConfig().spawnRadius();
		float yaw = yawFacing(x, z, center.getX(), center.getZ());
		int blockX = Location.locToBlock(x);
		int blockZ = Location.locToBlock(z);
		double y = highestSpawnYBelowLimit(game, blockX, blockZ);
		return new Location(game.world(), x, y, z, yaw, game.mapConfig().spawnPitch());
	}

	private double highestSpawnYBelowLimit(ArenaGame game, int blockX, int blockZ) {
		World world = game.world();
		int startY = Math.min(game.mapConfig().spawnYLimit() - 1, world.getMaxHeight() - 1);
		for (int y = startY; y >= world.getMinHeight(); y--) {
			if (!world.getBlockAt(blockX, y, blockZ).isPassable()) {
				return y + 1.0D;
			}
		}
		return game.mapConfig().spawnCenter().getY();
	}

	private float yawFacing(double fromX, double fromZ, double toX, double toZ) {
		double dx = toX - fromX;
		double dz = toZ - fromZ;
		return (float) Math.toDegrees(Math.atan2(-dx, dz));
	}

	private ItemStack leaveGameItem() {
		ItemStack item = new ItemStack(Material.RED_BED);
		ItemMeta meta = item.getItemMeta();
		if (meta != null) {
			meta.displayName(Text.mm("<red>离开游戏"));
			meta.getPersistentDataContainer().set(leaveGameKey, PersistentDataType.BYTE, (byte) 1);
			item.setItemMeta(meta);
		}
		return item;
	}

	public boolean isLeaveGameItem(ItemStack item) {
		if (item == null || item.getType() == Material.AIR) return false;
		ItemMeta meta = item.getItemMeta();
		return meta != null && meta.getPersistentDataContainer().has(leaveGameKey, PersistentDataType.BYTE);
	}

	private void prepareEliminatedPlayer(Player player, ArenaGame game) {
		player.getInventory().clear();
		PlayerLifecycleListener.resetPlayerState(player);
		player.setGameMode(GameMode.ADVENTURE);
		player.setAllowFlight(true);
		player.setFlying(true);
		player.setInvulnerable(true);
		player.setCollidable(false);
		player.getInventory().setItem(LEAVE_GAME_SLOT, leaveGameItem());
	}

	public void eliminate(Player player, String reason) {
		ArenaGame game = playerGames.get(player.getUniqueId());
		if (game == null || game.state() != GameState.RUNNING) return;
		if (!game.alivePlayers().remove(player.getUniqueId())) return;
		if (game.isHolder(player.getUniqueId())) {
			game.potatoHolder(null);
			game.previousHolder(null);
			game.lastTransferFrom(null);
		}
		if (scoreManager != null) scoreManager.handleElimination(game, player.getUniqueId());
		if (potatoManager != null) potatoManager.clearHolderEffects(player);
		prepareEliminatedPlayer(player, game);
		broadcastGame(game, Text.mm("<red>" + player.getName() + " 被淘汰了" + (reason == null ? "" : "（" + reason + "）")));
		updateGameVisibility(game);
		if (bossBarManager != null) bossBarManager.updateGame(game);
		checkWin(game);
	}

	public void handleQuit(Player player) {
		UUID uuid = player.getUniqueId();
		QueueArena queue = playerQueues.remove(uuid);
		if (queue != null) {
			queue.players().remove(uuid);
			if (bossBarManager != null) bossBarManager.clear(player);
			if (queue.players().isEmpty()) cleanupQueue(queue, true);
			else if (bossBarManager != null) bossBarManager.updateQueue(queue);
			return;
		}
		ArenaGame game = playerGames.remove(uuid);
		if (game != null) {
			boolean wasAlive = game.alivePlayers().remove(uuid);
			if (potatoManager != null) potatoManager.clearHolderEffects(player);
			if (game.isHolder(uuid)) {
				game.potatoHolder(null);
				game.previousHolder(null);
				game.lastTransferFrom(null);
				if (game.state() == GameState.RUNNING) potatoManager.scheduleNextRound(game);
			}
			if (bossBarManager != null) bossBarManager.clear(player);
			restoreVisibilityFor(player);
			updateGameVisibility(game);
			if (wasAlive) broadcastGame(game, Text.mm("<red>" + player.getName() + " 因退出游戏被淘汰"));
			if (wasAlive && scoreManager != null) scoreManager.handleElimination(game, uuid);
			if (bossBarManager != null) bossBarManager.updateGame(game);
			checkWin(game);
		}
	}

	public boolean isEliminated(Player player) {
		ArenaGame game = playerGames.get(player.getUniqueId());
		return game != null && !game.alivePlayers().contains(player.getUniqueId());
	}

	public void checkWin(ArenaGame game) {
		if (game == null || game.state() != GameState.RUNNING) return;
		if (game.alivePlayers().size() <= 1) {
			UUID winner = game.alivePlayers().stream().findFirst().orElse(null);
			finishGame(game, winner, "只剩最后一名玩家");
		}
	}

	private void finishGame(ArenaGame game, UUID winner, String reason) {
		if (game == null || game.state() != GameState.RUNNING) return;
		broadcastGame(game, Text.mm("<yellow>游戏结束原因：" + reason));
		String winnerName = winner == null ? null : Optional.ofNullable(Bukkit.getPlayer(winner)).map(Player::getName).orElse(winner.toString());
		if (winnerName == null) {
			broadcastGame(game, Text.mm("<gray>无人获胜！"));
			showGameTitle(game, "<gray>无人获胜", "<white>即将返回匹配", 5, 60, 10);
		} else {
			broadcastGame(game, Text.mm("<gold>获胜者：" + winnerName));
			showGameTitle(game, "<gold>" + winnerName + " 获胜", "<white>即将返回匹配", 5, 60, 10);
			Player winnerPlayer = Bukkit.getPlayer(winner);
			if (winnerPlayer != null) startWinnerFireworks(game, winnerPlayer);
		}
		if (scoreManager != null) scoreManager.finishSession(game, winner);
		endGame(game, false);
	}

	private void startWinnerFireworks(ArenaGame game, Player winner) {
		Bukkit.getScheduler().runTaskTimer(plugin, task -> {
			if (game.state() != GameState.ENDING || !winner.isOnline() || !winner.getWorld().equals(game.world())) {
				task.cancel();
				return;
			}
			spawnFirework(winner.getLocation().add((random.nextDouble() - 0.5) * 2.0, 0.5, (random.nextDouble() - 0.5) * 2.0));
		}, 0L, 20L);
	}

	private void spawnFirework(Location location) {
		location.getWorld().spawn(location, Firework.class, firework -> {
			FireworkMeta meta = firework.getFireworkMeta();
			meta.setPower(1);
			meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(Color.fromRGB(random.nextInt(256), random.nextInt(256), random.nextInt(256))).withFade(Color.WHITE).flicker(true).trail(true).build());
			firework.setFireworkMeta(meta);
		});
	}

	public void endGame(ArenaGame game, boolean immediate) {
		if (game == null || game.state() == GameState.ENDING) return;
		if (potatoManager != null) potatoManager.clearGame(game);
		game.state(GameState.ENDING);
		restoreGameVisibility(game);
		long delay = immediate ? 1L : 8L * 20L;
		int taskId = Bukkit.getScheduler().scheduleSyncDelayedTask(plugin, () -> {
			List<UUID> players = new ArrayList<>(game.players());
			for (UUID uuid : players) {
				playerGames.remove(uuid);
				Player player = Bukkit.getPlayer(uuid);
				if (player != null) {
					if (bossBarManager != null) bossBarManager.clear(player);
					player.getInventory().clear();
					PlayerLifecycleListener.resetPlayerState(player);
					PlayerUtil.healToMax(player);
					player.setGameMode(GameMode.ADVENTURE);
					joinQueue(player);
				}
			}
			gamesByWorldName.remove(game.world().getName());
			if (scoreManager != null) scoreManager.removeSession(game);
			Location fallback = Bukkit.getWorlds().getFirst().getSpawnLocation();
			Bukkit.getScheduler().runTaskLater(plugin, () -> arenaManager.discardArenaAsync(game.world(), fallback).whenComplete((v, throwable) -> {
				if (throwable != null) plugin.getLogger().warning("卸载游戏世界失败: " + throwable.getMessage());
			}), 100L);
		}, delay);
		game.endingTaskId(taskId);
	}

	private void updateGameVisibility(ArenaGame game) {
		for (UUID viewerUuid : game.players()) {
			Player viewer = Bukkit.getPlayer(viewerUuid);
			if (viewer == null) continue;
			boolean viewerAlive = game.alivePlayers().contains(viewerUuid);
			for (UUID targetUuid : game.players()) {
				Player target = Bukkit.getPlayer(targetUuid);
				if (target == null || viewer.equals(target)) continue;
				boolean targetAlive = game.alivePlayers().contains(targetUuid);
				if (viewerAlive && !targetAlive) viewer.hidePlayer(plugin, target);
				else viewer.showPlayer(plugin, target);
			}
		}
	}

	private void restoreVisibilityFor(Player player) {
		for (Player other : Bukkit.getOnlinePlayers()) {
			other.showPlayer(plugin, player);
			player.showPlayer(plugin, other);
		}
	}

	private void restoreGameVisibility(ArenaGame game) {
		for (UUID uuid : game.players()) {
			Player player = Bukkit.getPlayer(uuid);
			if (player != null) restoreVisibilityFor(player);
		}
	}

	private void cleanupQueue(QueueArena queue, boolean discardWorld) {
		queues.remove(queue);
		if (queue.countdownTaskId() != -1) Bukkit.getScheduler().cancelTask(queue.countdownTaskId());
		for (UUID uuid : new ArrayList<>(queue.players())) playerQueues.remove(uuid);
		queue.players().clear();
		if (discardWorld) {
			arenaManager.discardArenaAsync(queue.world(), null).whenComplete((v, throwable) -> {
				if (throwable != null) plugin.getLogger().warning("卸载 queue 世界失败: " + throwable.getMessage());
			});
		}
	}

	public void stopAll() {
		for (QueueArena queue : new ArrayList<>(queues)) cleanupQueue(queue, true);
		for (ArenaGame game : new ArrayList<>(gamesByWorldName.values())) endGame(game, true);
	}

	public void broadcastQueue(QueueArena queue, Component component) {
		for (UUID uuid : queue.players()) {
			Player player = Bukkit.getPlayer(uuid);
			if (player != null) player.sendMessage(component);
		}
		Bukkit.getConsoleSender().sendMessage(Component.text("[HotPotato/Queue] ").append(component));
	}

	public void broadcastGame(ArenaGame game, Component component) {
		for (UUID uuid : game.players()) {
			Player player = Bukkit.getPlayer(uuid);
			if (player != null) player.sendMessage(component);
		}
		Bukkit.getConsoleSender().sendMessage(Component.text("[HotPotato/Game] ").append(component));
	}

	private void showQueueTitle(QueueArena queue, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
		Title titleObject = createTitle(title, subtitle, fadeIn, stay, fadeOut);
		for (UUID uuid : queue.players()) {
			Player player = Bukkit.getPlayer(uuid);
			if (player != null) player.showTitle(titleObject);
		}
	}

	private void showGameTitle(ArenaGame game, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
		Title titleObject = createTitle(title, subtitle, fadeIn, stay, fadeOut);
		for (UUID uuid : game.players()) {
			Player player = Bukkit.getPlayer(uuid);
			if (player != null) player.showTitle(titleObject);
		}
	}

	private Title createTitle(String title, String subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
		return Title.title(
				Text.mm(title),
				Text.mm(subtitle),
				Title.Times.times(Duration.ofMillis(fadeInTicks * 50L), Duration.ofMillis(stayTicks * 50L), Duration.ofMillis(fadeOutTicks * 50L))
		);
	}

	private Location withWorld(Location relative, World world) {
		return new Location(world, relative.getX(), relative.getY(), relative.getZ(), relative.getYaw(), relative.getPitch());
	}

	public JavaPlugin plugin() { return plugin; }
	public Optional<ArenaGame> gameOf(Player player) { return Optional.ofNullable(playerGames.get(player.getUniqueId())); }
	public Optional<ArenaGame> gameByWorld(World world) { return Optional.ofNullable(gamesByWorldName.get(world.getName())); }
	public Optional<QueueArena> queueOf(Player player) { return Optional.ofNullable(playerQueues.get(player.getUniqueId())); }
	public int minPlayers() { return config.minPlayers(); }
	public int maxPlayers() { return config.maxPlayers(); }
	public int quickStartPlayers() { return config.quickStartPlayers(); }
	public List<QueueArena> queues() { return List.copyOf(queues); }
	public Collection<ArenaGame> games() { return List.copyOf(gamesByWorldName.values()); }
}
