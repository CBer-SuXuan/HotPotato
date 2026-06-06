package me.suxuan.hotpotato.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import me.suxuan.hotpotato.manager.GameManager;
import me.suxuan.hotpotato.model.ArenaGame;
import me.suxuan.hotpotato.model.QueueArena;
import me.suxuan.hotpotato.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.Optional;
import java.util.UUID;

public final class ChatListener implements Listener {
	private final GameManager gameManager;
	private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

	public ChatListener(GameManager gameManager) {
		this.gameManager = gameManager;
	}

	@EventHandler
	public void onChat(AsyncChatEvent event) {
		Player player = event.getPlayer();
		Optional<QueueArena> queueOptional = gameManager.queueOf(player);
		Optional<ArenaGame> gameOptional = gameManager.gameOf(player);
		if (queueOptional.isEmpty() && gameOptional.isEmpty()) return;
		event.setCancelled(true);
		String message = plain.serialize(event.message());
		if (queueOptional.isPresent()) {
			QueueArena queue = queueOptional.get();
			Component formatted = Text.mm("<gray>[等待中] <white>")
					.append(Component.text(player.getName()))
					.append(Text.mm(": <gray>"))
					.append(Component.text(message));
			for (UUID uuid : queue.players()) {
				Player target = Bukkit.getPlayer(uuid);
				if (target != null) target.sendMessage(formatted);
			}
			Bukkit.getConsoleSender().sendMessage(Text.plain("[HotPotato/QueueChat] " + player.getName() + ": " + message));
			return;
		}
		ArenaGame game = gameOptional.get();
		boolean eliminated = !game.alivePlayers().contains(player.getUniqueId());
		Component prefix = eliminated ? Text.mm("<gray>[已淘汰] <white>") : game.isHolder(player.getUniqueId()) ? Text.mm("<red>[山芋] <white>") : Text.mm("<green>[存活] <white>");
		Component formatted = prefix.append(Component.text(player.getName())).append(Text.mm(": <white>")).append(Component.text(message));
		for (UUID uuid : game.players()) {
			Player target = Bukkit.getPlayer(uuid);
			if (target != null) target.sendMessage(formatted);
		}
		Bukkit.getConsoleSender().sendMessage(Text.plain("[HotPotato/GameChat] " + player.getName() + ": " + message));
	}
}
