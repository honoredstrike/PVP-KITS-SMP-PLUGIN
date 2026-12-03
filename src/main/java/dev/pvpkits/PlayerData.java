package dev.pvpkits;

import dev.pvpkits.kits.Kit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Per-player runtime state: selected kit, cooldowns, ultimate charge and timed flags. */
public class PlayerData {

    private final UUID id;
    private Kit kit;
    private final long[] cooldownEnd = new long[3];
    private double ultCharge;
    private final Map<String, Long> states = new HashMap<>();
    private long hudPausedUntil;
    private int shards;

    // ---- power shards (ability damage boost) ----

    public int shards() {
        return shards;
    }

    public void setShards(int shards) {
        this.shards = Math.max(0, shards);
    }

    public PlayerData(UUID id) {
        this.id = id;
    }

    public UUID id() {
        return id;
    }

    public Kit kit() {
        return kit;
    }

    public void setKit(Kit kit) {
        this.kit = kit;
    }

    // ---- cooldowns (slot 1 or 2) ----

    public boolean onCooldown(int slot) {
        return remainingMs(slot) > 0;
    }

    public long remainingMs(int slot) {
        return Math.max(0, cooldownEnd[slot] - System.currentTimeMillis());
    }

    public void setCooldown(int slot, double seconds) {
        cooldownEnd[slot] = System.currentTimeMillis() + (long) (seconds * 1000);
    }

    public void resetCooldowns() {
        cooldownEnd[1] = 0;
        cooldownEnd[2] = 0;
    }

    // ---- ultimate ----

    public double ult() {
        return ultCharge;
    }

    public void setUlt(double value) {
        ultCharge = Math.max(0, Math.min(100, value));
    }

    public void addUlt(double amount) {
        setUlt(ultCharge + amount);
    }

    public boolean ultReady() {
        return ultCharge >= 100;
    }

    // ---- timed states ("parry", "nofall", "ult", ...) ----

    public void activate(String key, long millis) {
        states.put(key, System.currentTimeMillis() + millis);
    }

    public boolean isActive(String key) {
        Long until = states.get(key);
        if (until == null) return false;
        if (until < System.currentTimeMillis()) {
            states.remove(key);
            return false;
        }
        return true;
    }

    /** Returns true (and removes the state) if it was active. */
    public boolean consume(String key) {
        boolean active = isActive(key);
        states.remove(key);
        return active;
    }

    public void deactivate(String key) {
        states.remove(key);
    }

    public void clearStates() {
        states.clear();
    }

    public void reset() {
        resetCooldowns();
        ultCharge = 0;
        states.clear();
    }

    // ---- HUD ----

    public void pauseHud(long millis) {
        hudPausedUntil = System.currentTimeMillis() + millis;
    }

    public boolean hudPaused() {
        return System.currentTimeMillis() < hudPausedUntil;
    }
}
