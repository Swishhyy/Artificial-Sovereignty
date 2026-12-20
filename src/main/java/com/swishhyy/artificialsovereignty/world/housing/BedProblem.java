package com.swishhyy.artificialsovereignty.world.housing;

/** Why a bed is not valid housing, in words the King can act on. */
public enum BedProblem {
    UNLOADED("its chunk is not loaded, so it cannot be checked"),
    MISSING("the bed is gone"),
    BROKEN_HALVES("its head and foot halves do not match"),
    WRONG_DIMENSION("it is in another dimension"),
    TOO_DARK("block light is below the required minimum"),
    NO_SUPPORT("a half is not on a solid block"),
    OBSTRUCTED("the space above a half is not empty"),
    OCCUPIED("someone is sleeping in it"),
    HAZARD("lava, fire, soul fire, cactus or magma is within the hazard radius"),
    NO_ROOF("no solid roof within the required height"),
    EXPOSED("it can see the sky (not enclosed)"),
    CRAMPED("too little connected interior air"),
    NO_ENTRANCE("no open way (air, door or fence gate) leads from the bed to the outside"),
    RESERVED("another citizen already owns it"),
    UNREACHABLE("it is outside the claim and no path leads there from the King");

    private final String reason;

    BedProblem(String reason) {
        this.reason = reason;
    }

    public String reason() {
        return reason;
    }

    /** Whether the bed might be fine; only a definite failure should cost a citizen its home. */
    public boolean definite() {
        return this != UNLOADED;
    }
}
