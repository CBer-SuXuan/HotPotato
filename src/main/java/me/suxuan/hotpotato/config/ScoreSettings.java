package me.suxuan.hotpotato.config;

import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;

public record ScoreSettings(
		int eliminateHolder,
		int transfer,
		int survivalEachSeconds,
		int survivalPoints,
		int survivalMaxPoints,
		int win,
		int aliveAtEnd
) {
	public static ScoreSettings defaults() {
		return new ScoreSettings(10, 2, 30, 5, 50, 30, 10);
	}

	public static ScoreSettings fromSection(ConfigurationSection section) {
		return fromSection(section, defaults());
	}

	public static ScoreSettings fromSection(ConfigurationSection section, @NotNull ScoreSettings fallback) {
		ConfigurationSection survival = section == null ? null : section.getConfigurationSection("survival");
		return new ScoreSettings(
				getInt(section, "eliminate-holder", fallback.eliminateHolder()),
				getInt(section, "transfer", fallback.transfer()),
				Math.max(1, getInt(survival, "survival-each-seconds", fallback.survivalEachSeconds())),
				Math.max(0, getInt(survival, "survival-points", fallback.survivalPoints())),
				Math.max(0, getInt(survival, "survival-max-points", fallback.survivalMaxPoints())),
				getInt(section, "win", fallback.win()),
				getInt(section, "alive-at-end", fallback.aliveAtEnd())
		);
	}

	private static int getInt(ConfigurationSection section, @NotNull String path, int def) {
		return section == null ? def : section.getInt(path, def);
	}
}
