package com.swishhyy.artificialsovereignty.diplomacy;

import com.swishhyy.artificialsovereignty.players.PlayerRelations;

/** A kingdom's dealings with players and other kingdoms; parts are created on first use so older saves load. */
public final class Relations {
    public PlayerRelations players;
    public ForeignAffairs foreign;

    public PlayerRelations players() {
        if (players == null) players = new PlayerRelations();
        return players;
    }

    public ForeignAffairs foreign() {
        if (foreign == null) foreign = new ForeignAffairs();
        return foreign;
    }
}
