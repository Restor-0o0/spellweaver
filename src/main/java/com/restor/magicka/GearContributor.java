package com.restor.magicka;

/** Anything equipped on a player that contributes stats, traits, rules or spell patches. */
public interface GearContributor {
    void contribute(GearProfileBuilder profile);
}
