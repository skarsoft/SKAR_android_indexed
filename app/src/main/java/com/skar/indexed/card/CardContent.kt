package com.skar.indexed.card

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.util.UUID

/** Logical card width. The card is scaled so this width fills the screen (about 1 unit per dp). */
const val CARD_WIDTH = 400f
const val CARD_MIN_HEIGHT = 560f
const val CARD_BOTTOM_MARGIN = 40f
const val CARD_FORMAT_VERSION = 1

const val WHITE = 0xFFFFFFFF.toInt()
const val BLACK = 0xFF000000.toInt()

/** Everything on a card's canvas, in z-order (last is on top). Coordinates are card units. */
@Serializable
data class CardContent(
    val version: Int = CARD_FORMAT_VERSION,
    val objects: List<CanvasObject> = emptyList(),
)

@Serializable
sealed interface CanvasObject {
    val id: String
}

/** Rich text box. Height follows the content; [height] is the last measured value. */
@Serializable
@SerialName("text")
data class TextBox(
    override val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float = 40f,
    val html: String = "",
    val font: CardFont = CardFont.DEFAULT,
    /** ARGB; 0 = transparent. */
    val boxColor: Int = 0,
) : CanvasObject

@Serializable
@SerialName("image")
data class ImageItem(
    override val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    /** Degrees, clockwise, around the centre. */
    val rotation: Float = 0f,
    /** File name inside the app's image folder. */
    val file: String,
) : CanvasObject

@Serializable
@SerialName("stroke")
data class Stroke(
    override val id: String,
    val tool: PenTool,
    val color: Int,
    val width: Float,
    /** Flattened x0, y0, x1, y1, … */
    val points: List<Float>,
) : CanvasObject

@Serializable
@SerialName("shape")
data class Shape(
    override val id: String,
    val kind: ShapeKind,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val strokeColor: Int,
    val strokeWidth: Float,
    /** ARGB; 0 = no fill. */
    val fillColor: Int = 0,
) : CanvasObject

@Serializable
enum class CardFont { DEFAULT, SERIF, MONOSPACE, CURSIVE }

@Serializable
enum class PenTool { PEN, HIGHLIGHTER }

@Serializable
enum class ShapeKind { LINE, ARROW, RECTANGLE, ELLIPSE }

class CardFormatException(message: String) : Exception(message)

object CardJson {
    val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
        encodeDefaults = false
    }

    fun encode(c: CardContent): String = json.encodeToString(CardContent.serializer(), c)

    fun decode(text: String): CardContent {
        val content = try {
            json.decodeFromString(CardContent.serializer(), text)
        } catch (e: SerializationException) {
            throw CardFormatException("Unreadable card: ${e.message}")
        } catch (e: IllegalArgumentException) {
            throw CardFormatException("Unreadable card: ${e.message}")
        }
        if (content.version > CARD_FORMAT_VERSION) {
            throw CardFormatException("Card format ${content.version} is newer than this app supports")
        }
        return content
    }
}

fun newObjectId(): String = UUID.randomUUID().toString()

/** A new card: one empty full-width text box, ready for typing. */
fun newCardContent(): CardContent =
    CardContent(objects = listOf(TextBox(id = newObjectId(), x = 16f, y = 16f, width = CARD_WIDTH - 32f)))

fun CardContent.imageFiles(): Set<String> =
    objects.filterIsInstance<ImageItem>().mapTo(mutableSetOf()) { it.file }
