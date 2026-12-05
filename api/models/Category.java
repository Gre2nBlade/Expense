package models;

import util.Json;

/**
 * Сущность «Категория».
 */
public class Category {

    public int id;
    public String name;
    public String type;  // income | expense
    public String color; // #RRGGBB

    public Category() {}

    public Category(int id, String name, String type, String color) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.color = color;
    }

    public String toJson() {
        return "{\"id\":" + Json.numInt(id) +
                ",\"name\":" + Json.quote(name) +
                ",\"type\":" + Json.quote(type) +
                ",\"color\":" + Json.quote(color != null ? color : "#87A9FF") + "}";
    }
}
