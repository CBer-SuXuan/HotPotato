package me.suxuan.hotpotato.manager;

import me.suxuan.hotpotato.config.ScoreSettings;
import me.suxuan.hotpotato.model.ArenaGame;
import me.suxuan.hotpotato.model.GameScoreSession;
import me.suxuan.hotpotato.model.PlayerRoundScore;
import me.suxuan.hotpotato.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class GameScoreManager {
	private ScoreSettings settings;
	private final Map<String, GameScoreSession> sessions = new HashMap<>();

	public GameScoreManager(@NotNull ScoreSettings settings) {
		this.settings = settings;
	}

	public void updateSettings(@NotNull ScoreSettings settings) {
		this.settings = settings;
	}

	public void startSession(@NotNull ArenaGame game) {
		GameScoreSession session = new GameScoreSession(game.id());
		long now = System.currentTimeMillis();
		for (UUID uuid : game.players()) {
			Player player = Bukkit.getPlayer(uuid);
			String name = player == null ? uuid.toString() : player.getName();
			session.scores().put(uuid, new PlayerRoundScore(uuid, name, now));
		}
		sessions.put(game.id(), session);
	}

	public void recordTransfer(@NotNull ArenaGame game, @NotNull UUID uuid) {
		PlayerRoundScore score = scoreOf(game, uuid);
		if (score != null) score.addTransfer();
	}

	public void recordHolderElimination(@NotNull ArenaGame game, @NotNull UUID uuid) {
		PlayerRoundScore score = scoreOf(game, uuid);
		if (score != null) score.addHolderElimination();
	}

	public void handleElimination(@NotNull ArenaGame game, @NotNull UUID victim) {
		GameScoreSession session = sessions.get(game.id());
		if (session == null || session.finished()) return;
		finalizeSurvival(session.scores().get(victim), System.currentTimeMillis(), game.mapConfig().scoreSettings());
	}

	public void finishSession(@NotNull ArenaGame game, UUID winner) {
		GameScoreSession session = sessions.get(game.id());
		if (session == null || session.finished()) return;
		ScoreSettings mapSettings = game.mapConfig().scoreSettings();
		long now = System.currentTimeMillis();
		for (PlayerRoundScore score : session.scoreValues()) {
			finalizeSurvival(score, now, mapSettings);
			if (winner != null && winner.equals(score.uuid())) {
				score.winScore(mapSettings.win());
			}
			if (game.alivePlayers().contains(score.uuid())) {
				score.aliveAtEndScore(mapSettings.aliveAtEnd());
			}
		}
		session.finished(true);
		sendSummary(game, session);
	}

	public void removeSession(@NotNull ArenaGame game) {
		sessions.remove(game.id());
	}

	public Optional<GameScoreSession> sessionOf(@NotNull ArenaGame game) {
		return Optional.ofNullable(sessions.get(game.id()));
	}

	public int totalScore(@NotNull ArenaGame game, @NotNull UUID uuid) {
		PlayerRoundScore score = scoreOf(game, uuid);
		if (score == null) return 0;
		ScoreSettings mapSettings = game.mapConfig().scoreSettings();
		return score.totalScore(mapSettings.transfer(), mapSettings.eliminateHolder());
	}

	public UUID highestScorerAmong(@NotNull ArenaGame game, Collection<UUID> candidates) {
		return candidates.stream()
				.max(Comparator.comparingInt((UUID uuid) -> totalScore(game, uuid)).thenComparing(UUID::toString))
				.orElse(null);
	}

	private PlayerRoundScore scoreOf(ArenaGame game, UUID uuid) {
		GameScoreSession session = sessions.get(game.id());
		if (session == null || session.finished()) return null;
		return session.scores().get(uuid);
	}

	private void finalizeSurvival(PlayerRoundScore score, long now, ScoreSettings scoreSettings) {
		if (score == null || score.survivalFinalized()) return;
		score.survivalEndedAtMillis(now);
		int seconds = (int) Math.max(0L, (now - score.survivalStartedAtMillis()) / 1000L);
		int points = (seconds / scoreSettings.survivalEachSeconds()) * scoreSettings.survivalPoints();
		points = Math.min(points, scoreSettings.survivalMaxPoints());
		score.survivalSeconds(seconds);
		score.survivalScore(points);
	}

	private void sendSummary(ArenaGame game, GameScoreSession session) {
		ScoreSettings mapSettings = game.mapConfig().scoreSettings();
		List<PlayerRoundScore> ranking = ranking(session.scoreValues(), mapSettings);
		Component header = Text.mm("<gold>===== 本局积分排行 =====");
		Component footer = Text.mm("<gold>======================");
		for (UUID uuid : game.players()) {
			Player player = Bukkit.getPlayer(uuid);
			if (player == null) continue;
			player.sendMessage(header);
			for (int i = 0; i < Math.min(3, ranking.size()); i++) {
				PlayerRoundScore score = ranking.get(i);
				player.sendMessage(Text.mm("<yellow>#" + (i + 1) + " " + score.name() + " - " + total(score, mapSettings) + "分"));
			}
			player.sendMessage(footer);
			PlayerRoundScore own = session.scores().get(uuid);
			if (own != null) sendOwnDetail(player, own, mapSettings);
		}
	}

	private void sendOwnDetail(Player player, PlayerRoundScore score, ScoreSettings scoreSettings) {
		player.sendMessage(Text.mm("<aqua>你的本局积分：" + total(score, scoreSettings) + "分"));
		player.sendMessage(Text.mm("<gray>传递山芋：" + score.transfers() + " × " + scoreSettings.transfer()));
		player.sendMessage(Text.mm("<gray>造成爆炸淘汰：" + score.holderEliminations() + " × " + scoreSettings.eliminateHolder()));
		player.sendMessage(Text.mm("<gray>存活：" + score.survivalSeconds() + "秒，获得 " + score.survivalScore() + "分"));
		player.sendMessage(Text.mm("<gray>胜利奖励：" + score.winScore() + "分"));
		player.sendMessage(Text.mm("<gray>存活到结束奖励：" + score.aliveAtEndScore() + "分"));
	}

	private List<PlayerRoundScore> ranking(Collection<PlayerRoundScore> scores, ScoreSettings scoreSettings) {
		List<PlayerRoundScore> ranking = new ArrayList<>(scores);
		ranking.sort(Comparator
				.comparingInt((PlayerRoundScore score) -> total(score, scoreSettings)).reversed()
				.thenComparing(PlayerRoundScore::holderEliminations, Comparator.reverseOrder())
				.thenComparing(PlayerRoundScore::transfers, Comparator.reverseOrder())
				.thenComparing(PlayerRoundScore::survivalSeconds, Comparator.reverseOrder())
				.thenComparing(PlayerRoundScore::name));
		return ranking;
	}

	private int total(PlayerRoundScore score, ScoreSettings scoreSettings) {
		return score.totalScore(scoreSettings.transfer(), scoreSettings.eliminateHolder());
	}
}
