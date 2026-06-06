package me.suxuan.hotpotato.model;

import java.util.UUID;

public final class PlayerRoundScore {
	private final UUID uuid;
	private final String name;
	private final long survivalStartedAtMillis;
	private long survivalEndedAtMillis;
	private int transfers;
	private int holderEliminations;
	private int survivalSeconds;
	private int survivalScore;
	private int winScore;
	private int aliveAtEndScore;
	private boolean survivalFinalized;

	public PlayerRoundScore(UUID uuid, String name, long survivalStartedAtMillis) {
		this.uuid = uuid;
		this.name = name;
		this.survivalStartedAtMillis = survivalStartedAtMillis;
	}

	public UUID uuid() { return uuid; }
	public String name() { return name; }
	public long survivalStartedAtMillis() { return survivalStartedAtMillis; }
	public long survivalEndedAtMillis() { return survivalEndedAtMillis; }
	public void survivalEndedAtMillis(long value) { this.survivalEndedAtMillis = value; this.survivalFinalized = true; }
	public int transfers() { return transfers; }
	public void addTransfer() { transfers++; }
	public int holderEliminations() { return holderEliminations; }
	public void addHolderElimination() { holderEliminations++; }
	public int survivalSeconds() { return survivalSeconds; }
	public void survivalSeconds(int value) { this.survivalSeconds = value; }
	public int survivalScore() { return survivalScore; }
	public void survivalScore(int value) { this.survivalScore = value; }
	public int winScore() { return winScore; }
	public void winScore(int value) { this.winScore = value; }
	public int aliveAtEndScore() { return aliveAtEndScore; }
	public void aliveAtEndScore(int value) { this.aliveAtEndScore = value; }
	public boolean survivalFinalized() { return survivalFinalized; }

	public int totalScore(int transferPoints, int eliminateHolderPoints) {
		return transfers * transferPoints + holderEliminations * eliminateHolderPoints + survivalScore + winScore + aliveAtEndScore;
	}
}
