package me.suxuan.hotpotato.manager;

import me.suxuan.hotpotato.config.PotatoSettings;
import me.suxuan.hotpotato.model.ArenaGame;
import me.suxuan.hotpotato.model.GameState;
import me.suxuan.hotpotato.util.Text;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;

import java.time.Duration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public final class PotatoManager {
	public static final int HOLDER_ITEM_SLOT = 4;
	private static final String HOLDER_GLOW_TEAM = "hp_holder_glow";

	private final JavaPlugin plugin;
	private final GameManager gameManager;
	private final Random random = new Random();

	public PotatoManager(@NotNull JavaPlugin plugin, @NotNull GameManager gameManager) {
		this.plugin = plugin;
		this.gameManager = gameManager;
	}

	public void startFirstRound(@NotNull ArenaGame game) {
		game.potatoRound(0);
		startNextRound(game);
	}

	public void startNextRound(@NotNull ArenaGame game) {
		if (game.state() != GameState.RUNNING || game.alivePlayers().size() <= 1) return;
		cancelNextRoundTask(game);
		cancelPotatoTask(game);
		List<UUID> alive = new ArrayList<>(game.alivePlayers());
		UUID holder = alive.get(random.nextInt(alive.size()));
		assignHolder(game, holder, null);
		game.potatoRound(game.potatoRound() + 1);
		int eliminated = Math.max(0, game.players().size() - game.alivePlayers().size());
		game.potatoFuseLeftSeconds(game.mapConfig().potatoSettings().fuseForRound(eliminated));
		gameManager.broadcastGame(game, Text.mm("<gold>新一轮山芋已出现！"));
		startFuseTask(game);
	}

	private void startFuseTask(@NotNull ArenaGame game) {
		int taskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(plugin, () -> {
			if (game.state() != GameState.RUNNING) return;
			Player holder = currentHolder(game);
			if (holder == null || !holder.isOnline() || !game.alivePlayers().contains(holder.getUniqueId())) {
				scheduleNextRound(game);
				return;
			}
			int seconds = game.potatoFuseLeftSeconds();
			showHolderEffects(game, holder, seconds);
			if (gameManager.bossBarManager() != null) gameManager.bossBarManager().updateGame(game);
			if (seconds <= 0) {
				explodeCurrentHolder(game);
				return;
			}
			game.potatoFuseLeftSeconds(seconds - 1);
		}, 0L, 20L);
		game.potatoTaskId(taskId);
	}

	private void showHolderEffects(ArenaGame game, Player holder, int seconds) {
		holder.sendActionBar(Text.mm("<red>烫手山芋将在 <yellow>" + Math.max(0, seconds) + " 秒<red> 后爆炸！快打别人传出去！"));
		Location effectLocation = holder.getLocation().add(0, 1.0, 0);
		holder.getWorld().spawnParticle(Particle.FLAME, effectLocation, 18, 0.4, 0.6, 0.4, 0.03);
		holder.getWorld().spawnParticle(Particle.SMOKE, effectLocation, 8, 0.35, 0.45, 0.35, 0.01);
		if (seconds <= 5 && seconds > 0) {
			holder.getWorld().spawnParticle(Particle.LAVA, effectLocation, 4, 0.3, 0.35, 0.3, 0.0);
		}
		if (seconds == 10 || seconds == 5 || seconds == 3 || seconds == 2 || seconds == 1) {
			holder.playSound(holder.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0F, 1.6F);
			holder.showTitle(createTitle("<red>烫手山芋", "<yellow>" + seconds + " 秒后爆炸", 0, 20, 5));
		}
		for (UUID uuid : game.players()) {
			Player player = Bukkit.getPlayer(uuid);
			if (player != null && !player.equals(holder) && seconds <= 5 && seconds > 0) {
				player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5F, 1.2F);
			}
		}
	}

	public boolean tryTransfer(@NotNull Player attacker, @NotNull Player victim) {
		if (attacker.equals(victim)) return false;
		ArenaGame game = gameManager.gameOf(attacker).orElse(null);
		if (game == null || game.state() != GameState.RUNNING) return false;
		if (!game.equals(gameManager.gameOf(victim).orElse(null))) return false;
		UUID attackerId = attacker.getUniqueId();
		UUID victimId = victim.getUniqueId();
		if (!game.isHolder(attackerId) || !game.isAlive(victimId)) return false;
		long now = System.currentTimeMillis();
		Long cooldown = game.transferCooldownUntilMillis().get(attackerId);
		if (cooldown != null && cooldown > now) {
			attacker.sendActionBar(Text.mm("<red>山芋刚刚传递过，稍等一下！"));
			return true;
		}
		assignHolder(game, victimId, attackerId);
		int cooldownMillis = game.mapConfig().potatoSettings().transferCooldownTicks() * 50;
		game.transferCooldownUntilMillis().put(victimId, now + cooldownMillis);
		game.transferCooldownUntilMillis().put(attackerId, now + cooldownMillis);
		if (gameManager.scoreManager() != null) gameManager.scoreManager().recordTransfer(game, attackerId);
		applyTransferKnockback(attacker, victim);
		playTransferHitFeedback(attacker, victim);
		gameManager.broadcastGame(game, Text.mm("<yellow>" + attacker.getName() + " 把烫手山芋传给了 " + victim.getName() + "！"));
		attacker.playSound(attacker.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1.0F, 1.0F);
		victim.playSound(victim.getLocation(), Sound.ENTITY_CREEPER_PRIMED, 1.0F, 1.2F);
		return true;
	}

	private void applyTransferKnockback(Player attacker, Player victim) {
		Vector direction = victim.getLocation().toVector().subtract(attacker.getLocation().toVector());
		direction.setY(0.0D);
		if (direction.lengthSquared() < 0.0001D) {
			direction = attacker.getLocation().getDirection().setY(0.0D);
		}
		if (direction.lengthSquared() < 0.0001D) {
			direction = new Vector(0.0D, 0.0D, 1.0D);
		}
		direction.normalize();
		victim.setVelocity(direction.multiply(0.65D).setY(0.28D));
	}

	private void playTransferHitFeedback(Player attacker, Player victim) {
		victim.playHurtAnimation(0.0F);
		victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.8F, 1.2F);
		victim.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, victim.getLocation().add(0, 1.0, 0), 6, 0.3, 0.4, 0.3, 0.02);
		attacker.playSound(attacker.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.8F, 1.1F);
	}

	public void assignHolder(@NotNull ArenaGame game, UUID holder, UUID previousHolder) {
		UUID old = game.potatoHolder();
		if (old != null) {
			Player oldPlayer = Bukkit.getPlayer(old);
			if (oldPlayer != null) clearHolderEffects(oldPlayer);
		}
		game.previousHolder(previousHolder);
		game.lastTransferFrom(previousHolder);
		game.potatoHolder(holder);
		Player newHolder = Bukkit.getPlayer(holder);
		if (newHolder == null) return;
		applyHolderGlow(newHolder);
		PotatoSettings settings = game.mapConfig().potatoSettings();
		newHolder.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, settings.holderSpeedAmplifier(), true, false, true));
		if (settings.giveHolderItem()) {
			newHolder.getInventory().setItem(HOLDER_ITEM_SLOT, holderItem());
		}
		newHolder.showTitle(createTitle("<red>你拿到了烫手山芋！", "<white>攻击别人把它传出去", 5, 40, 10));
	}

	private Title createTitle(String title, String subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
		return Title.title(
				Text.mm(title),
				Text.mm(subtitle),
				Title.Times.times(Duration.ofMillis(fadeInTicks * 50L), Duration.ofMillis(stayTicks * 50L), Duration.ofMillis(fadeOutTicks * 50L))
		);
	}

	public void explodeCurrentHolder(@NotNull ArenaGame game) {
		if (game.state() != GameState.RUNNING) return;
		cancelPotatoTask(game);
		UUID holderId = game.potatoHolder();
		if (holderId == null) {
			scheduleNextRound(game);
			return;
		}
		Player holder = Bukkit.getPlayer(holderId);
		if (holder != null) {
			Location location = holder.getLocation();
			holder.getWorld().spawnParticle(Particle.EXPLOSION, location.clone().add(0, 1, 0), 1);
			holder.getWorld().playSound(holder.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1.0F, 1.0F);
			UUID scorer = game.lastTransferFrom();
			if (scorer != null && !scorer.equals(holderId) && gameManager.scoreManager() != null) {
				gameManager.scoreManager().recordHolderElimination(game, scorer);
			}
			game.potatoHolder(null);
			game.previousHolder(null);
			game.lastTransferFrom(null);
			gameManager.eliminate(holder, "山芋爆炸");
		} else {
			game.potatoHolder(null);
			game.previousHolder(null);
			game.lastTransferFrom(null);
		}
		if (game.state() == GameState.RUNNING && game.alivePlayers().size() > 1) scheduleNextRound(game);
	}

	public void scheduleNextRound(@NotNull ArenaGame game) {
		if (game.state() != GameState.RUNNING || game.alivePlayers().size() <= 1) return;
		cancelPotatoTask(game);
		cancelNextRoundTask(game);
		game.potatoHolder(null);
		int delaySeconds = game.mapConfig().potatoSettings().roundDelaySeconds();
		int taskId = Bukkit.getScheduler().scheduleSyncDelayedTask(plugin, () -> startNextRound(game), delaySeconds * 20L);
		game.nextRoundTaskId(taskId);
	}

	public void cancelPotatoTask(@NotNull ArenaGame game) {
		if (game.potatoTaskId() != -1) {
			Bukkit.getScheduler().cancelTask(game.potatoTaskId());
			game.potatoTaskId(-1);
		}
	}

	public void cancelNextRoundTask(@NotNull ArenaGame game) {
		if (game.nextRoundTaskId() != -1) {
			Bukkit.getScheduler().cancelTask(game.nextRoundTaskId());
			game.nextRoundTaskId(-1);
		}
	}

	private void applyHolderGlow(@NotNull Player player) {
		Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
		Team team = board.getTeam(HOLDER_GLOW_TEAM);
		if (team == null) {
			team = board.registerNewTeam(HOLDER_GLOW_TEAM);
		}
		team.color(NamedTextColor.RED);
		team.addEntry(player.getName());
		player.setGlowing(true);
	}

	private void removeHolderGlow(@NotNull Player player) {
		Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
		Team team = board.getTeam(HOLDER_GLOW_TEAM);
		if (team != null) {
			team.removeEntry(player.getName());
		}
		player.setGlowing(false);
	}

	public void clearHolderEffects(@NotNull Player player) {
		removeHolderGlow(player);
		player.removePotionEffect(PotionEffectType.SPEED);
		ItemStack item = player.getInventory().getItem(HOLDER_ITEM_SLOT);
		if (item != null && item.getType() == Material.POISONOUS_POTATO) {
			player.getInventory().setItem(HOLDER_ITEM_SLOT, null);
		}
	}

	public void clearGame(@NotNull ArenaGame game) {
		cancelPotatoTask(game);
		cancelNextRoundTask(game);
		UUID holder = game.potatoHolder();
		if (holder != null) {
			Player player = Bukkit.getPlayer(holder);
			if (player != null) clearHolderEffects(player);
		}
		game.potatoHolder(null);
		game.previousHolder(null);
		game.lastTransferFrom(null);
	}

	private Player currentHolder(ArenaGame game) {
		UUID holder = game.potatoHolder();
		return holder == null ? null : Bukkit.getPlayer(holder);
	}

	private ItemStack holderItem() {
		ItemStack item = new ItemStack(Material.POISONOUS_POTATO);
		ItemMeta meta = item.getItemMeta();
		if (meta != null) {
			meta.displayName(Text.mm("<red>烫手山芋！快传出去！"));
			item.setItemMeta(meta);
		}
		return item;
	}
}
