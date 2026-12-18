package com.amy.app.data;

import com.amy.app.data.Models.BoardItem;
import com.amy.app.data.Models.Look;
import com.amy.app.data.Models.Product;
import com.amy.app.data.Models.Project;
import com.amy.app.data.Models.SaveBoard;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Helpers for the Studio boards and Discover looks (the website's StudioApi). */
public final class Studio {
    private Studio() {}

    /** Rooms are stored in small letters: "living" → "Living". Each entry: { value, label }. */
    public static final String[][] ROOMS = {
            {"living", "Living"}, {"bedroom", "Bedroom"}, {"dining", "Dining"}, {"kitchen", "Kitchen"}, {"workspace", "Workspace"}, {"bathroom", "Bathroom"},
    };
    public static final String[][] PROJECT_ROOMS = {
            {"living", "Living"}, {"bedroom", "Bedroom"}, {"dining", "Dining"}, {"kitchen", "Kitchen"}, {"bathroom", "Bathroom"}, {"workspace", "Workspace"}, {"outdoor", "Outdoor"},
    };
    public static final List<String> LOOK_STYLES = Arrays.asList("Modern", "Art Deco", "Scandinavian", "Classic", "Mediterranean");
    /** Each style with the gradient that shows it: { style, mood }. */
    public static final String[][] PROJECT_STYLES = {
            {"Classic", "salon"}, {"Scandinavian", "linen"}, {"Modern", "stone"}, {"Art Deco", "moss"}, {"Mediterranean", "walnut"},
    };
    private static final String[] MOODS = {"salon", "linen", "moss", "stone", "walnut", "dusk"};

    public static String statusLabel(String status) {
        if ("in_progress".equals(status)) return "In progress";
        if ("done".equals(status)) return "Completed";
        return "Planning";
    }

    public static String roomLabel(String value) {
        if (value == null) return "";
        for (String[] r : ROOMS) if (r[0].equals(value)) return r[1];
        for (String[] r : PROJECT_ROOMS) if (r[0].equals(value)) return r[1];
        return value.isEmpty() ? "" : value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }

    public static String lookMood(String id) {
        int sum = 0;
        for (char c : (id == null ? "" : id).toCharArray()) sum += c;
        return MOODS[sum % MOODS.length];
    }

    public static String projectMood(String style) {
        for (String[] s : PROJECT_STYLES) if (s[0].equals(style)) return s[1];
        return "linen";
    }

    /** A full piece inside a look or a board item (null when the API only sent its id). */
    public static Product product(JsonElement el) {
        if (el == null || !el.isJsonObject()) return null;
        try {
            return Net.gson.fromJson(el, Product.class);
        } catch (Exception e) {
            return null;
        }
    }

    public static Look look(JsonElement el) {
        if (el == null || !el.isJsonObject()) return null;
        try {
            return Net.gson.fromJson(el, Look.class);
        } catch (Exception e) {
            return null;
        }
    }

    public static String idOf(JsonElement el) {
        if (el == null || el.isJsonNull()) return null;
        if (el.isJsonObject()) {
            JsonElement id = el.getAsJsonObject().get("_id");
            return id != null ? id.getAsString() : null;
        }
        return el.getAsString();
    }

    /** The id of the owner (a plain id or a filled-in person). */
    public static String ownerId(Project project) {
        try {
            return idOf(project.owner);
        } catch (Exception e) {
            return null;
        }
    }

    /** What a board item keeps of a piece. */
    public static JsonObject pieceJson(Product p) {
        JsonObject o = new JsonObject();
        o.addProperty("_id", p.id);
        o.addProperty("name", p.name);
        o.addProperty("priceCents", p.priceCents);
        o.addProperty("currency", p.currency);
        o.addProperty("stock", p.stock);
        JsonArray photos = new JsonArray();
        if (p.imageUrls != null) for (String u : p.imageUrls) photos.add(u);
        o.add("imageUrls", photos);
        return o;
    }

    public static JsonObject lookJson(Look l) {
        JsonObject o = new JsonObject();
        o.addProperty("_id", l.id);
        o.addProperty("title", l.title);
        JsonArray photos = new JsonArray();
        if (l.imageUrls != null) for (String u : l.imageUrls) photos.add(u);
        o.add("imageUrls", photos);
        return o;
    }

    /** Saves the whole board (the API replaces it). Full objects are turned back into ids. Run in the background. */
    public static List<BoardItem> saveBoard(String projectId, List<BoardItem> items) throws Exception {
        List<BoardItem> out = new ArrayList<>();
        for (BoardItem item : items) {
            BoardItem c = item.copy();
            c.id = null;
            if (c.product != null) c.product = new JsonPrimitive(idOf(c.product));
            if (c.design != null) c.design = new JsonPrimitive(idOf(c.design));
            out.add(c);
        }
        return Net.get(Net.api().saveBoard(projectId, new SaveBoard(out)));
    }

    /** Puts pieces on a project's board ("Add to a project"), under what is already there. Run in the background. */
    public static void addPiecesToBoard(String projectId, List<String> productIds) throws Exception {
        List<BoardItem> board = new ArrayList<>(Net.get(Net.api().project(projectId)).moodboard);
        double top = 0;
        for (BoardItem b : board) top = Math.max(top, b.y + b.height);
        for (int i = 0; i < productIds.size(); i++) {
            BoardItem item = new BoardItem("furniture");
            item.product = new JsonPrimitive(productIds.get(i));
            item.x = 20 + (i % 3) * 240;
            item.y = top + 20 + (i / 3) * 300;
            item.width = 220;
            item.height = 270;
            item.z = board.size() + i;
            board.add(item);
        }
        saveBoard(projectId, board);
    }
}
