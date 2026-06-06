package me.suxuan.hotpotato.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.jetbrains.annotations.NotNull;

public final class Text {
	private static final MiniMessage MINI = MiniMessage.miniMessage();

	private Text() {
	}

	public static Component mm(@NotNull String input) {
		return MINI.deserialize(input);
	}

	public static Component plain(@NotNull String input) {
		return Component.text(input);
	}
}
