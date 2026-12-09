package com.temo.app.model

import kotlinx.serialization.Serializable
import kotlin.math.hypot

/** A point on the floor plan, in metres. x = east, y = south (screen down). */
@Serializable
data class V2(val x: Float, val y: Float) {
    operator fun plus(o: V2) = V2(x + o.x, y + o.y)
    operator fun minus(o: V2) = V2(x - o.x, y - o.y)
    operator fun times(k: Float) = V2(x * k, y * k)
    fun len(): Float = hypot(x, y)
    fun dist(o: V2): Float = hypot(x - o.x, y - o.y)
}

@Serializable
data class Wall(val id: Long, val a: V2, val b: V2) {
    val length: Float get() = a.dist(b)
}

/** A door or plain opening on a wall, from t0 to t1 along the wall (0..1). */
@Serializable
data class Door(val id: Long, val wallId: Long, val t0: Float, val t1: Float, val kind: String = KIND_DOOR) {
    companion object {
        const val KIND_DOOR = "door"
        const val KIND_OPENING = "open"
    }
}

/** A trap or station. side: "in", "out" or "ceiling". */
@Serializable
data class Item(
    val id: Long,
    val type: String,
    val number: Int,
    val pos: V2,
    val side: String,
    val photo: String? = null,
) {
    companion object {
        const val IN = "in"
        const val OUT = "out"
        const val CEILING = "ceiling"
    }
}

/** Free text on the plan. A place label counts toward the number of places. */
@Serializable
data class Note(
    val id: Long,
    val text: String,
    val pos: V2,
    val size: Float = 12f,
    val underline: Boolean = true,
    val isPlace: Boolean = false,
)

@Serializable
data class Plan(
    val walls: List<Wall> = emptyList(),
    val doors: List<Door> = emptyList(),
    val items: List<Item> = emptyList(),
    val notes: List<Note> = emptyList(),
)

@Serializable
data class Project(
    val id: String,
    val name: String,
    val site: String = "",
    val company: String = "",
    val technician: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val plan: Plan,
    /** The plan exactly as captured; edits never touch it. */
    val original: Plan,
    val siteLogo: String? = null,
    val companyLogo: String? = null,
)

/** How one kind of trap looks: its letter and a geometric shape. */
@Serializable
data class ItemType(val key: String, val letter: String, val shape: String, val solid: Boolean)

object Shapes {
    val all = listOf("square", "circle", "triangle", "diamond", "hexagon", "pentagon")
}

val DefaultTypes = listOf(
    ItemType("L", "L", "square", false),
    ItemType("F", "F", "circle", false),
    ItemType("B", "B", "square", true),
    ItemType("G", "G", "circle", true),
)

val TypeKeys = listOf("L", "F", "B", "G")

@Serializable
data class AppSettings(
    val holdSeconds: Float = 2f,
    val sensitivity: Float = 70f,
    val autoRecognize: Boolean = true,
    val snap90: Boolean = true,
    val haptics: Boolean = true,
    val removeLogoBg: Boolean = true,
    val showLengths: Boolean = true,
    val itemPhotos: Boolean = false,
    val companyName: String = "",
    val companyLogo: String? = null,
    val technician: String = "",
    val types: List<ItemType> = DefaultTypes,
) {
    fun type(key: String): ItemType = types.firstOrNull { it.key == key } ?: DefaultTypes.first { it.key == key }
}

fun newId(): Long = System.nanoTime()
