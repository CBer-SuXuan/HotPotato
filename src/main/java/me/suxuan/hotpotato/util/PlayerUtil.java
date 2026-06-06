package me.suxuan.hotpotato.util;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class PlayerUtil {
	private PlayerUtil() {
	}

	public static void healToMax(@NotNull Player player) {
		AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
		double targetHealth = maxHealth == null ? 20.0D : maxHealth.getValue();
		player.setHealth(Math.min(targetHealth, Math.max(0.0D, targetHealth)));
	}
}
