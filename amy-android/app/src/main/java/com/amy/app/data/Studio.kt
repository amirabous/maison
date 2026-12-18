package com.amy.app.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Helpers for the Studio boards and Discover looks (the website's StudioApi). */
object Studio {
    /** "living" → "Living" (rooms are stored in small letters). */
    val ROOMS = listOf("living" to "Living", "bedroom" to "Bedroom", "dining" to "Dining", "kitchen" to "Kitchen", "workspace" to "Workspace", "bathroom" to "Bathroom")
    val PROJECT_ROOMS = listOf("living" to "Living", "bedroom" to "Bedroom", "dining" to "Dining", "kitchen" to "Kitchen", "bathroom" to "Bathroom", "workspace" to "Workspace", "outdoor" to "Outdoor")
    val LOOK_STYLES = listOf("Modern", "Art Deco", "Scandinavian", "Classic", "Mediterranean")
    val PROJECT_STYLES = listOf("Classic" to "salon", "Scandinavian" to "linen", "Modern" to "stone", "Art Deco" to "moss", "Mediterranean" to "walnut")
    val STATUS_LABELS = mapOf("planning" to "Planning", "in_progress" to "In progress", "done" to "Completed")
    private val MOODS = listOf("salon", "linen", "moss", "stone", "walnut", "dusk")

    fun roomLabel(value: String?): String =
        (ROOMS + PROJECT_ROOMS).firstOrNull { it.first == value }?.second ?: value?.replaceFirstChar { it.uppercase() } ?: ""

    fun lookMood(id: String) = MOODS[id.sumOf { it.code } % MOODS.size]
    fun projectMood(style: String?) = PROJECT_STYLES.firstOrNull { it.first == style }?.second ?: "linen"

    /** A full piece inside a look or a board item (null when the API only sent its id). */
    fun product(el: JsonElement?): Product? =
        (el as? JsonObject)?.let { runCatching { Network.json.decodeFromJsonElement(Product.serializer(), it) }.getOrNull() }

    fun look(el: JsonElement?): Look? =
        (el as? JsonObject)?.let { runCatching { Network.json.decodeFromJsonElement(Look.serializer(), it) }.getOrNull() }

    fun idOf(el: JsonElement): String = (el as? JsonObject)?.get("_id")?.jsonPrimitive?.content ?: el.jsonPrimitive.content

    /** The id of the owner (a plain id or a filled-in person). */
    fun ownerId(project: Project): String? = project.owner?.let { runCatching { idOf(it) }.getOrNull() }

    /** What a board item keeps of a piece. */
    fun pieceJson(p: Product): JsonObject = buildJsonObject {
        put("_id", p.id); put("name", p.name); put("priceCents", p.priceCents); put("currency", p.currency); put("stock", p.stock)
        put("imageUrls", kotlinx.serialization.json.JsonArray(p.imageUrls.map { JsonPrimitive(it) }))
    }

    fun lookJson(l: Look): JsonObject = buildJsonObject {
        put("_id", l.id); put("title", l.title)
        put("imageUrls", kotlinx.serialization.json.JsonArray(l.imageUrls.map { JsonPrimitive(it) }))
    }

    /** Saves the whole board (the API replaces it). Full objects are turned back into ids. */
    suspend fun saveBoard(projectId: String, items: List<BoardItem>): List<BoardItem> =
        Network.api.saveBoard(projectId, SaveBoard(items.map { item ->
            item.copy(
                id = null,
                product = item.product?.let { JsonPrimitive(idOf(it)) },
                design = item.design?.let { JsonPrimitive(idOf(it)) },
            )
        }))

    /** Puts pieces on a project's board ("Add to a project"), under what is already there. */
    suspend fun addPiecesToBoard(projectId: String, productIds: List<String>) {
        val board = Network.api.project(projectId).moodboard
        val top = board.maxOfOrNull { it.y + it.height } ?: 0.0
        val added = productIds.mapIndexed { i, id ->
            BoardItem(
                type = "furniture", product = JsonPrimitive(id),
                x = 20.0 + (i % 3) * 240, y = top + 20 + (i / 3) * 300, width = 220.0, height = 270.0, z = board.size + i,
            )
        }
        saveBoard(projectId, board + added)
    }
}
