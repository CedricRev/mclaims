package me.cedricrev.mclaims.config;

import org.bukkit.configuration.ConfigurationSection;

public record SoundSpec(String key, float volume, float pitch) {

    public static SoundSpec load(ConfigurationSection section) {
        if (section == null) {
            return null;
        }
        String key = section.getString("key", "").trim();
        if (key.isEmpty()) {
            return null;
        }
        float volume = (float) section.getDouble("volume", 1.0);
        float pitch = (float) section.getDouble("pitch", 1.0);
        return new SoundSpec(key, volume, pitch);
    }
}
