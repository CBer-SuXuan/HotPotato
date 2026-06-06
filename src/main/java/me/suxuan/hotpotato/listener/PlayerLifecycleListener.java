package me.suxuan.hotpotato.listener;

import me.suxuan.hotpotato.manager.GameManager;
import me.suxuan.hotpotato.model.ArenaGame;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

public final class PlayerLifecycleListener implements Listener {
	private final GameManager gameManager;

	public PlayerLifecycleListener(@NotNull GameManager gameManager) {
		this.gameManager = gameManager;
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent event) {
		event.joinMessage(null);
		Player player = event.getPlayer();
		player.getInventory().clear();
		resetPlayerState(player);
		if (player.isOp()) {
			World mainWorld = Bukkit.getWorld("world");
			if (mainWorld == null)
				mainWorld = Bukkit.getWorlds().getFirst();
			player.setGameMode(GameMode.CREATIVE);
			player.teleportAsync(mainWorld.getSpawnLocation());
			return;
		}
		gameManager.joinQueue(player);
	}

	@EventHandler
	public void onFoodLevelChange(FoodLevelChangeEvent event) {
		if (!(event.getEntity() instanceof Player player)) return;
		if (gameManager.gameOf(player).isPresent() || gameManager.queueOf(player).isPresent()) {
			event.setCancelled(true);
			player.setFoodLevel(20);
			player.setSaturation(20.0F);
		}
	}

	@EventHandler
	public void onRegainHealth(EntityRegainHealthEvent event) {
		if (!(event.getEntity() instanceof Player player)) return;
		if (gameManager.gameOf(player).isEmpty()) return;
		if (event.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED
				|| event.getRegainReason() == EntityRegainHealthEvent.RegainReason.REGEN) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onDropItem(PlayerDropItemEvent event) {
		Player player = event.getPlayer();
		if (isManagedPlayer(player)) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onPickupItem(EntityPickupItemEvent event) {
		if (!(event.getEntity() instanceof Player player)) return;
		if (isManagedPlayer(player)) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onPickupArrow(PlayerPickupArrowEvent event) {
		if (isManagedPlayer(event.getPlayer())) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onPortal(PlayerPortalEvent event) {
		if (isManagedPlayer(event.getPlayer())) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onTeleport(PlayerTeleportEvent event) {
		Player player = event.getPlayer();
		if (!isManagedPlayer(player)) return;
		PlayerTeleportEvent.TeleportCause cause = event.getCause();
		if (cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
				|| cause == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL
				|| cause == PlayerTeleportEvent.TeleportCause.END_PORTAL) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onInteractEntity(PlayerInteractEntityEvent event) {
		if (isManagedPlayer(event.getPlayer())) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onSwapHandItems(PlayerSwapHandItemsEvent event) {
		if (isManagedPlayer(event.getPlayer())) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onDeath(PlayerDeathEvent event) {
		Player player = event.getPlayer();
		Optional<ArenaGame> optional = gameManager.gameOf(player);
		if (optional.isEmpty() || !optional.get().world().equals(player.getWorld())) return;
		event.getDrops().clear();
		event.setDroppedExp(0);
		event.deathMessage(null);
		gameManager.eliminate(player, "死亡");
		Bukkit.getScheduler().runTaskLater(gameManager.plugin(), () -> {
			if (player.isOnline() && player.isDead()) {
				player.spigot().respawn();
			}
		}, 2L);
	}

	@EventHandler
	public void onRespawn(PlayerRespawnEvent event) {
		Player player = event.getPlayer();
		Optional<ArenaGame> optional = gameManager.gameOf(player);
		if (optional.isEmpty()) return;
		ArenaGame game = optional.get();
		Location respawn = player.getLocation().clone();
		respawn.setWorld(game.world());
		event.setRespawnLocation(respawn);
		Bukkit.getScheduler().runTask(gameManager.plugin(), () -> {
			if (!player.isOnline()) return;
			player.setGameMode(GameMode.ADVENTURE);
			player.setAllowFlight(true);
			player.setFlying(true);
			player.setInvulnerable(true);
			player.setCollidable(false);
		});
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		event.quitMessage(null);
		gameManager.handleQuit(event.getPlayer());
	}

	private boolean isManagedPlayer(Player player) {
		return gameManager.gameOf(player).isPresent() || gameManager.queueOf(player).isPresent();
	}

	public static void resetPlayerState(Player player) {
		player.setAllowFlight(false);
		player.setFlying(false);
		player.setInvulnerable(false);
		player.setCollidable(true);
		player.setGlowing(false);
		player.setFireTicks(0);
		player.setFreezeTicks(0);
		player.setFoodLevel(20);
		player.setSaturation(20.0F);
		player.setExhaustion(0.0F);
		player.setExp(0.0F);
		player.setLevel(0);
		player.setFallDistance(0.0F);
		player.setArrowsInBody(0);
		player.setCooldown(org.bukkit.Material.POISONOUS_POTATO, 0);
		player.setCooldown(org.bukkit.Material.RED_DYE, 0);
		player.setCooldown(org.bukkit.Material.LIME_DYE, 0);
		for (PotionEffect effect : player.getActivePotionEffects()) {
			player.removePotionEffect(effect.getType());
		}
	}

	@EventHandler
	public void onChangedWorld(PlayerChangedWorldEvent event) {
		Player player = event.getPlayer();
		Optional<ArenaGame> optional = gameManager.gameOf(player);
		if (optional.isPresent() && !player.getWorld().equals(optional.get().world())) {
			gameManager.eliminate(player, "离开竞技场");
		}
	}
}
