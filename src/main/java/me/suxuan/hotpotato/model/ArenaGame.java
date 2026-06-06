package me.suxuan.hotpotato.model;

import me.suxuan.hotpotato.config.MapConfig;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ArenaGame {
	private final String id;
	private final World world;
	private final MapConfig mapConfig;
	private final Set<UUID> players = new LinkedHashSet<>();
	private final Set<UUID> alivePlayers = new HashSet<>();
	private final Map<UUID, Long> transferCooldownUntilMillis = new HashMap<>();
	private GameState state = GameState.WAITING;
	private int countdownTaskId = -1;
	private int endingTaskId = -1;
	private int gameTimerTaskId = -1;
	private int potatoTaskId = -1;
	private int nextRoundTaskId = -1;
	private int timeLeftSeconds;
	private int potatoFuseLeftSeconds;
	private int potatoRound;
	private UUID potatoHolder;
	private UUID previousHolder;
	private UUID lastTransferFrom;

	public ArenaGame(@NotNull String id, @NotNull World world, @NotNull MapConfig mapConfig) {
		this.id = id;
		this.world = world;
		this.mapConfig = mapConfig;
	}

	public String id() { return id; }
	public World world() { return world; }
	public MapConfig mapConfig() { return mapConfig; }
	public Set<UUID> players() { return players; }
	public Set<UUID> alivePlayers() { return alivePlayers; }
	public Map<UUID, Long> transferCooldownUntilMillis() { return transferCooldownUntilMillis; }
	public GameState state() { return state; }
	public void state(@NotNull GameState state) { this.state = state; }
	public int countdownTaskId() { return countdownTaskId; }
	public void countdownTaskId(int countdownTaskId) { this.countdownTaskId = countdownTaskId; }
	public int endingTaskId() { return endingTaskId; }
	public void endingTaskId(int endingTaskId) { this.endingTaskId = endingTaskId; }
	public int gameTimerTaskId() { return gameTimerTaskId; }
	public void gameTimerTaskId(int gameTimerTaskId) { this.gameTimerTaskId = gameTimerTaskId; }
	public int potatoTaskId() { return potatoTaskId; }
	public void potatoTaskId(int potatoTaskId) { this.potatoTaskId = potatoTaskId; }
	public int nextRoundTaskId() { return nextRoundTaskId; }
	public void nextRoundTaskId(int nextRoundTaskId) { this.nextRoundTaskId = nextRoundTaskId; }
	public int timeLeftSeconds() { return timeLeftSeconds; }
	public void timeLeftSeconds(int timeLeftSeconds) { this.timeLeftSeconds = timeLeftSeconds; }
	public int potatoFuseLeftSeconds() { return potatoFuseLeftSeconds; }
	public void potatoFuseLeftSeconds(int potatoFuseLeftSeconds) { this.potatoFuseLeftSeconds = potatoFuseLeftSeconds; }
	public int potatoRound() { return potatoRound; }
	public void potatoRound(int potatoRound) { this.potatoRound = potatoRound; }
	public UUID potatoHolder() { return potatoHolder; }
	public void potatoHolder(UUID potatoHolder) { this.potatoHolder = potatoHolder; }
	public UUID previousHolder() { return previousHolder; }
	public void previousHolder(UUID previousHolder) { this.previousHolder = previousHolder; }
	public UUID lastTransferFrom() { return lastTransferFrom; }
	public void lastTransferFrom(UUID lastTransferFrom) { this.lastTransferFrom = lastTransferFrom; }
	public boolean isAlive(UUID uuid) { return alivePlayers.contains(uuid); }
	public boolean isHolder(UUID uuid) { return uuid != null && uuid.equals(potatoHolder); }
}
