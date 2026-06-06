package me.suxuan.hotpotato;

import me.suxuan.hotpotato.command.HotPotatoCommand;
import me.suxuan.hotpotato.config.PluginConfig;
import me.suxuan.hotpotato.hook.HotPotatoExpansion;
import me.suxuan.hotpotato.listener.ChatListener;
import me.suxuan.hotpotato.listener.GameProtectionListener;
import me.suxuan.hotpotato.listener.PlayerLifecycleListener;
import me.suxuan.hotpotato.manager.GameManager;
import me.suxuan.hotpotato.manager.GameScoreManager;
import me.suxuan.hotpotato.manager.GameBossBarManager;
import me.suxuan.hotpotato.manager.PotatoManager;
import me.suxuan.slimearena.api.ArenaManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class HotPotato extends JavaPlugin {
	private PluginConfig pluginConfig;
	private GameManager gameManager;

	@Override
	public void onEnable() {
		saveDefaultConfig();
		ArenaManager arenaManager = loadArenaManager();
		if (arenaManager == null) {
			getLogger().severe("未能获取 SlimeArenaAPI 的 ArenaManager 服务，插件将禁用。通常表示 SlimeArenaAPI 未正确加载。");
			getServer().getPluginManager().disablePlugin(this);
			return;
		}

		try {
			this.pluginConfig = new PluginConfig(this);
		} catch (Exception exception) {
			getLogger().severe("读取配置失败: " + exception.getMessage());
			exception.printStackTrace();
			getServer().getPluginManager().disablePlugin(this);
			return;
		}

		this.gameManager = new GameManager(this, arenaManager, pluginConfig);
		PotatoManager potatoManager = new PotatoManager(this, gameManager);
		GameScoreManager scoreManager = new GameScoreManager(pluginConfig.scoreSettings());
		GameBossBarManager bossBarManager = new GameBossBarManager(gameManager);
		this.gameManager.setPotatoManager(potatoManager);
		this.gameManager.setScoreManager(scoreManager);
		this.gameManager.setBossBarManager(bossBarManager);
		this.gameManager.startPositionChecks();

		Bukkit.getPluginManager().registerEvents(new GameProtectionListener(gameManager), this);
		Bukkit.getPluginManager().registerEvents(new PlayerLifecycleListener(gameManager), this);
		Bukkit.getPluginManager().registerEvents(new ChatListener(gameManager), this);

		if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
			new HotPotatoExpansion(gameManager).register();
			getLogger().info("已注册 PlaceholderAPI 占位符: %hotpotato_...%");
		}

		PluginCommand command = getCommand("hp");
		if (command != null) {
			HotPotatoCommand executor = new HotPotatoCommand(gameManager, this::reloadPluginConfig);
			command.setExecutor(executor);
			command.setTabCompleter(executor);
		}

		getLogger().info("HotPotato 已启用。玩家进服会自动进入 queue 匹配地图。");
	}

	private ArenaManager loadArenaManager() {
		RegisteredServiceProvider<ArenaManager> registration = getServer().getServicesManager().getRegistration(ArenaManager.class);
		return registration == null ? null : registration.getProvider();
	}

	public PluginConfig reloadPluginConfig() {
		this.pluginConfig = new PluginConfig(this);
		if (gameManager != null) gameManager.updateConfig(pluginConfig);
		return pluginConfig;
	}

	@Override
	public void onDisable() {
		if (gameManager != null) {
			gameManager.stopPositionChecks();
			gameManager.stopAll();
		}
	}
}
