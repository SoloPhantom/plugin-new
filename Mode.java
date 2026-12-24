package dev.phantom.cycle;

public enum Mode {
    SURVIVAL, HARDCORE, LIFESTEAL;

    public String pretty() {
        return name().charAt(0) + name().substring(1).toLowerCase();
    }
}
