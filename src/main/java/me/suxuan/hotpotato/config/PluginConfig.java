package me.suxuan.hotpotato.config;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class PluginConfig {
	private final JavaPlugin plugin;
	private String queueTemplateWorld;
	private int minPlayers;
	private int maxPlayers;
	private int longCountdownSeconds;
	private int quickCountdownSeconds;
	private int quickCountdownPercent;
	private Location queueSpawn;
	private PotatoSettings potatoSettings;
	private ScoreSettings scoreSettings;
	private List<MapConfig> maps;

	public PluginConfig(@NotNull JavaPlugin plugin) {
		this.plugin = plugin;
		reload();
	}

	public void reload() {
		plugin.reloadConfig();
		ensureDefaultMapConfig();
		FileConfiguration config = plugin.getConfig();
		queueTemplateWorld = config.getString("queue-template-world", "queue");
		minPlayers = config.getInt("min-players", 2);
		maxPlayers = config.getInt("max-players", 20);
		longCountdownSeconds = config.getInt("long-countdown-seconds", 60);
		quickCountdownSeconds = config.getInt("quick-countdown-seconds", 10);
		quickCountdownPercent = Math.clamp(config.getInt("quick-countdown-percent", 80), 1, 100);
		if (minPlayers > maxPlayers) minPlayers = maxPlayers;
		queueSpawn = readRelativeLocation(config.getConfigurationSection("queue-spawn"));
		potatoSettings = PotatoSettings.fromConfig(config.getConfigurationSection("potato"));
		scoreSettings = ScoreSettings.fromSection(config.getConfigurationSection("score"));
		maps = loadMaps();
		if (maps.isEmpty()) throw new IllegalStateException("没有可用地图配置，请检查 plugins/HotPotato/map/*.yml");
	}

	private void ensureDefaultMapConfig() {
		File mapDir = new File(plugin.getDataFolder(), "map");
		if (!mapDir.exists() && !mapDir.mkdirs()) throw new IllegalStateException("无法创建地图配置目录: " + mapDir.getAbsolutePath());
		String[] files = mapDir.list();
		if (files == null || files.length == 0) plugin.saveResource("map/hot_potato.yml", false);
	}

	private List<MapConfig> loadMaps() {
		File mapDir = new File(plugin.getDataFolder(), "map");
		File[] files = mapDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".yml"));
		List<MapConfig> result = new ArrayList<>();
		if (files == null) return result;
		for (File file : files) {
			try {
				result.add(MapConfig.fromFile(file, potatoSettings, scoreSettings));
			} catch (Exception exception) {
				plugin.getLogger().severe("加载地图配置失败 " + file.getName() + ": " + exception.getMessage());
			}
		}
		result.sort(Comparator.comparing(MapConfig::id));
		return List.copyOf(result);
	}

	private Location readRelativeLocation(ConfigurationSection section) {
		if (section == null) return new Location(null, 0.5, 80.0, 0.5, 0.0F, 0.0F);
		return new Location(null, section.getDouble("x"), section.getDouble("y"), section.getDouble("z"),
				(float) section.getDouble("yaw"), (float) section.getDouble("pitch"));
	}

	public String queueTemplateWorld() { return queueTemplateWorld; }
	public int minPlayers() { return minPlayers; }
	public int maxPlayers() { return maxPlayers; }
	public int longCountdownSeconds() { return longCountdownSeconds; }
	public int quickCountdownSeconds() { return quickCountdownSeconds; }
	public int quickCountdownPercent() { return quickCountdownPercent; }
	public int quickStartPlayers() { return Math.max(minPlayers, (int) Math.ceil(maxPlayers * (quickCountdownPercent / 100.0))); }
	public Location queueSpawn() { return queueSpawn.clone(); }
	public PotatoSettings potatoSettings() { return potatoSettings; }
	public ScoreSettings scoreSettings() { return scoreSettings; }
	public List<MapConfig> maps() { return maps; }
}
