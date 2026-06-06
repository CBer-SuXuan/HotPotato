package me.suxuan.hotpotato.config;

import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;

public record PotatoSettings(
		int defaultFuseSeconds,
		int minFuseSeconds,
		int fuseDecreasePerElimination,
		int transferCooldownTicks,
		int holderSpeedAmplifier,
		boolean giveHolderItem,
		int roundDelaySeconds
) {
	public static PotatoSettings defaults() {
		return new PotatoSettings(20, 8, 1, 20, 1, true, 3);
	}

	public static PotatoSettings fromConfig(ConfigurationSection section) {
		return fromConfig(section, defaults());
	}

	public static PotatoSettings fromConfig(ConfigurationSection section, @NotNull PotatoSettings fallback) {
		return new PotatoSettings(
				Math.max(1, getInt(section, "default-fuse-seconds", fallback.defaultFuseSeconds())),
				Math.max(1, getInt(section, "min-fuse-seconds", fallback.minFuseSeconds())),
				Math.max(0, getInt(section, "fuse-decrease-per-elimination", fallback.fuseDecreasePerElimination())),
				Math.max(0, getInt(section, "transfer-cooldown-ticks", fallback.transferCooldownTicks())),
				Math.max(0, getInt(section, "holder-speed-amplifier", fallback.holderSpeedAmplifier())),
				getBoolean(section, "give-holder-item", fallback.giveHolderItem()),
				Math.max(1, getInt(section, "round-delay-seconds", fallback.roundDelaySeconds()))
		);
	}

	public int fuseForRound(int eliminatedCount) {
		return Math.max(minFuseSeconds, defaultFuseSeconds - Math.max(0, eliminatedCount) * fuseDecreasePerElimination);
	}

	private static int getInt(ConfigurationSection section, String path, int def) {
		return section == null ? def : section.getInt(path, def);
	}

	private static boolean getBoolean(ConfigurationSection section, String path, boolean def) {
		return section == null ? def : section.getBoolean(path, def);
	}
}
