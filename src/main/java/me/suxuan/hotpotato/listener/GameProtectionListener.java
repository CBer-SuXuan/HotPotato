package me.suxuan.hotpotato.listener;

import me.suxuan.hotpotato.manager.GameManager;
import me.suxuan.hotpotato.model.ArenaGame;
import me.suxuan.hotpotato.model.GameState;
import me.suxuan.hotpotato.util.Text;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

public final class GameProtectionListener implements Listener {
	private final GameManager gameManager;

	public GameProtectionListener(@NotNull GameManager gameManager) {
		this.gameManager = gameManager;
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void onInteract(PlayerInteractEvent event) {
		if (!event.getAction().isRightClick()) return;
		if (event.getHand() != EquipmentSlot.HAND) return;
		Player player = event.getPlayer();
		ItemStack item = player.getInventory().getItemInMainHand();
		if (gameManager.isLeaveGameItem(item)) {
			event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
			event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
			event.setCancelled(true);
			if (!gameManager.leaveCurrentGameToQueue(player)) player.sendActionBar(Text.mm("<red>当前无法离开游戏"));
			return;
		}
		if (gameManager.isEliminated(player)) {
			event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
			event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
			event.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onBucketFill(PlayerBucketFillEvent event) {
		if (isManaged(event.getPlayer())) event.setCancelled(true);
	}

	@EventHandler(ignoreCancelled = true)
	public void onBucketEmpty(PlayerBucketEmptyEvent event) {
		if (isManaged(event.getPlayer())) event.setCancelled(true);
	}

	@EventHandler(ignoreCancelled = true)
	public void onInventoryOpen(InventoryOpenEvent event) {
		if (event.getPlayer() instanceof Player player && isManaged(player)) event.setCancelled(true);
	}

	@EventHandler(ignoreCancelled = true)
	public void onInventoryClick(InventoryClickEvent event) {
		if (event.getWhoClicked() instanceof Player player && isManaged(player)) event.setCancelled(true);
	}

	@EventHandler(ignoreCancelled = true)
	public void onInventoryDrag(InventoryDragEvent event) {
		if (event.getWhoClicked() instanceof Player player && isManaged(player)) event.setCancelled(true);
	}

	@EventHandler(ignoreCancelled = true)
	public void onBlockPlace(BlockPlaceEvent event) {
		Player player = event.getPlayer();
		if (isManaged(player)) {
			event.setCancelled(true);
			player.sendActionBar(Text.mm("<red>本模式不能放置方块"));
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onBlockBreak(BlockBreakEvent event) {
		Player player = event.getPlayer();
		if (isManaged(player)) {
			event.setCancelled(true);
			player.sendActionBar(Text.mm("<red>本模式不能破坏方块"));
		}
	}

	@EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
	public void onEntityExplode(EntityExplodeEvent event) {
		if (gameManager.gameByWorld(event.getLocation().getWorld()).isPresent()) event.blockList().clear();
	}

	@EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
	public void onBlockExplode(BlockExplodeEvent event) {
		if (gameManager.gameByWorld(event.getBlock().getWorld()).isPresent()) event.blockList().clear();
	}

	@EventHandler(ignoreCancelled = true)
	public void onAnyDamage(EntityDamageEvent event) {
		if (!(event.getEntity() instanceof Player player)) return;
		Optional<ArenaGame> optional = gameManager.gameOf(player);
		if (gameManager.queueOf(player).isPresent() || gameManager.isEliminated(player) || optional.map(game -> game.state() == GameState.ENDING).orElse(false)) {
			event.setCancelled(true);
			player.setFireTicks(0);
			player.setFallDistance(0.0F);
		}
	}

	@EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
	public void onDamage(EntityDamageByEntityEvent event) {
		if (!(event.getEntity() instanceof Player victim)) return;
		Entity damager = event.getDamager();
		if (gameManager.queueOf(victim).isPresent() || gameManager.isEliminated(victim)) {
			event.setCancelled(true);
			return;
		}
		if (!(damager instanceof Player attacker)) return;
		if (gameManager.queueOf(attacker).isPresent() || gameManager.isEliminated(attacker)) {
			event.setCancelled(true);
			return;
		}
		Optional<ArenaGame> victimGame = gameManager.gameOf(victim);
		Optional<ArenaGame> attackerGame = gameManager.gameOf(attacker);
		if (victimGame.isPresent() && attackerGame.isPresent() && victimGame.get() == attackerGame.get()) {
			event.setCancelled(true);
			if (gameManager.potatoManager() != null) gameManager.potatoManager().tryTransfer(attacker, victim);
		}
	}

	private boolean isManaged(Player player) {
		return gameManager.gameOf(player).isPresent() || gameManager.queueOf(player).isPresent();
	}
}
