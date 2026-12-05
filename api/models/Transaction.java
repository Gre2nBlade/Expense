package models;

import util.Json;

/**
 * Сущность «Транзакция» (доход или расход).
 */
public class Transaction {

    public int id;
    public String type;        // income | expense
    public double amount;
    public Integer categoryId; // null — без категории
    public String date;        // YYYY-MM-DD
    public String comment;

    public Transaction() {}

    public Transaction(int id, String type, double amount, Integer categoryId, String date, String comment) {
        this.id = id;
        this.type = type;
        this.amount = amount;
        this.categoryId = categoryId;
        this.date = date;
        this.comment = comment == null ? "" : comment;
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        sb.append("\"id\":").append(Json.numInt(id)).append(',');
        sb.append("\"type\":").append(Json.quote(type)).append(',');
        sb.append("\"amount\":").append(Json.num(amount)).append(',');
        sb.append("\"category_id\":").append(categoryId == null ? "null" : Json.numInt(categoryId)).append(',');
        sb.append("\"date\":").append(Json.quote(date)).append(',');
        sb.append("\"comment\":").append(Json.quote(comment != null ? comment : ""));
        sb.append('}');
        return sb.toString();
    }
}
