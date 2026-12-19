package com.swishhyy.artificialsovereignty.world.housing;

/**
 * What makes a bed acceptable housing. Light always applies; {@code safety} adds support, headroom,
 * occupancy and nearby hazards. Roof, enclosure and interior air come from housing.json (0/false = off).
 */
public record BedRequirements(int minimumLight, boolean safety, int roofHeight, boolean enclosure, int minInteriorAir) {}
