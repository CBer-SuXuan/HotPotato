package me.suxuan.hotpotato.config;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.Objects;

public record MapConfig(
		String id,
		String displayName,
		String templateWorld,
		int weight,
		PotatoSettings potatoSettings,
		ScoreSettings scoreSettings,
		Location spawnCenter,
		double spawnRadius,
		float spawnPitch,
		int spawnYLimit
) {
	public static MapConfig fromFile(@NotNull File file, @NotNull PotatoSettings defaultPotatoSettings, @NotNull ScoreSettings defaultScoreSettings) {
		YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
		String fileName = file.getName();
		String id = fileName.endsWith(".yml") ? fileName.substring(0, fileName.length() - 4) : fileName;
		String displayName = config.getString("display-name", id);
		String templateWorld = config.getString("template-world", id);
		int weight = Math.max(1, config.getInt("weight", 1));
		PotatoSettings potatoSettings = PotatoSettings.fromConfig(config.getConfigurationSection("potato"), defaultPotatoSettings);
		ScoreSettings scoreSettings = ScoreSettings.fromSection(config.getConfigurationSection("score"), defaultScoreSettings);
		ConfigurationSection spawnCircle = Objects.requireNonNull(config.getConfigurationSection("spawn-circle"), "地图 " + id + " 缺少 spawn-circle 配置");
		Location spawnCenter = readLocation(Objects.requireNonNull(spawnCircle.getConfigurationSection("center"), "地图 " + id + " 缺少 spawn-circle.center 配置"));
		double spawnRadius = spawnCircle.getDouble("radius", 8.0D);
		if (spawnRadius <= 0.0D) throw new IllegalStateException("地图 " + id + " 的 spawn-circle.radius 必须大于 0");
		float spawnPitch = (float) spawnCircle.getDouble("pitch", 10.0D);
		int spawnYLimit = spawnCircle.getInt("y-limit", Location.locToBlock(spawnCenter.getY()) + 32);
		return new MapConfig(id, displayName, templateWorld, weight, potatoSettings, scoreSettings, spawnCenter, spawnRadius, spawnPitch, spawnYLimit);
	}

	private static Location readLocation(ConfigurationSection section) {
		return new Location(null, section.getDouble("x"), section.getDouble("y"), section.getDouble("z"), 0.0F, 0.0F);
	}
}
