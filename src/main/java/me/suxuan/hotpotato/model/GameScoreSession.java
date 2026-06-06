package me.suxuan.hotpotato.model;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class GameScoreSession {
	private final String gameId;
	private final Map<UUID, PlayerRoundScore> scores = new LinkedHashMap<>();
	private boolean finished;

	public GameScoreSession(String gameId) {
		this.gameId = gameId;
	}

	public String gameId() {
		return gameId;
	}

	public Map<UUID, PlayerRoundScore> scores() {
		return scores;
	}

	public Collection<PlayerRoundScore> scoreValues() {
		return scores.values();
	}

	public boolean finished() {
		return finished;
	}

	public void finished(boolean finished) {
		this.finished = finished;
	}
}
