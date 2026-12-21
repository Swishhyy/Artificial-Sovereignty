package com.swishhyy.artificialsovereignty.world.observation;

/** Test bridge to the package-private scorecard renderer. */
public final class RealmVitalsAccess {
    private RealmVitalsAccess() {}

    public static String render(int citizens, int loaded, float health, float armour, int armed, int housed,
                                int food, int need, int hurt, int deaths) {
        return render(citizens, loaded, health, armour, armed, housed, food, need, hurt, deaths, 0);
    }

    public static String render(int citizens, int loaded, float health, float armour, int armed, int housed,
                                int food, int need, int hurt, int deaths, int hungry) {
        return RealmVitals.render(new RealmVitals.Counts(citizens, loaded, health, armour, armed, housed, food, need, hurt, deaths, hungry));
    }
}
