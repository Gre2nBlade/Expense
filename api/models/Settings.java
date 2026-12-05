package models;

import util.Json;

/**
 * Настройки приложения (включая налоги).
 */
public class Settings {

    public boolean taxEnabled;
    public double taxRate; // доля, например 0.13

    public Settings(boolean taxEnabled, double taxRate) {
        this.taxEnabled = taxEnabled;
        this.taxRate = taxRate;
    }

    public String toJson() {
        return "{\"tax_enabled\":" + taxEnabled +
                ",\"tax_rate\":" + Json.num(taxRate) + "}";
    }
}
