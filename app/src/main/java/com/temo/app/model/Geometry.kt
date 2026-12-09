package com.temo.app.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class Bounds(val minX: Float, val minY: Float, val maxX: Float, val maxY: Float) {
    val w get() = maxX - minX
    val h get() = maxY - minY
}

fun Plan.bounds(): Bounds {
    val pts = walls.flatMap { listOf(it.a, it.b) } + items.map { it.pos } + notes.map { it.pos }
    if (pts.isEmpty()) return Bounds(0f, 0f, 4f, 3f)
    var b = Bounds(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y })
    if (b.w < 1f) b = b.copy(minX = b.minX - 0.5f, maxX = b.maxX + 0.5f)
    if (b.h < 1f) b = b.copy(minY = b.minY - 0.5f, maxY = b.maxY + 0.5f)
    return b
}

/** Distinct wall corners (endpoints closer than 2 cm count as one). */
fun Plan.vertices(): List<V2> {
    val out = mutableListOf<V2>()
    for (w in walls) for (p in listOf(w.a, w.b)) if (out.none { it.dist(p) < 0.02f }) out += p
    return out
}

fun Plan.totalWallLength(): Float = walls.sumOf { it.length.toDouble() }.toFloat()

fun Plan.places(): Int = notes.count { it.isPlace }

fun Plan.nextNumber(type: String): Int = (items.filter { it.type == type }.maxOfOrNull { it.number } ?: 0) + 1

fun Plan.count(type: String, side: String? = null): Int =
    items.count { it.type == type && (side == null || it.side == side) }

/** Parameter of the closest point on segment ab to p, clamped to 0..1. */
fun projectT(p: V2, a: V2, b: V2): Float {
    val d = b - a
    val l2 = d.x * d.x + d.y * d.y
    if (l2 < 1e-6f) return 0f
    return (((p.x - a.x) * d.x + (p.y - a.y) * d.y) / l2).coerceIn(0f, 1f)
}

fun lerp(a: V2, b: V2, t: Float) = V2(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

data class WallHit(val wall: Wall, val t: Float, val point: V2, val dist: Float)

fun Plan.nearestWall(p: V2): WallHit? = walls.map {
    val t = projectT(p, it.a, it.b)
    val q = lerp(it.a, it.b, t)
    WallHit(it, t, q, q.dist(p))
}.minByOrNull { it.dist }

/**
 * A point is inside when walls surround it: a ray in each of the four directions hits a wall.
 * Unlike even-odd ray casting this isn't fooled by interior walls.
 */
fun Plan.isInside(p: V2): Boolean {
    if (walls.isEmpty()) return false
    val dirs = listOf(V2(1f, 0.0013f), V2(-1f, 0.0017f), V2(0.0011f, 1f), V2(0.0019f, -1f))
    return dirs.all { d -> walls.any { w -> rayHits(p, d, w.a, w.b) } }
}

private fun rayHits(o: V2, d: V2, a: V2, b: V2): Boolean {
    val e = b - a
    val den = d.x * e.y - d.y * e.x
    if (kotlin.math.abs(den) < 1e-9f) return false
    val ao = a - o
    val t = (ao.x * e.y - ao.y * e.x) / den
    val u = (ao.x * d.y - ao.y * d.x) / den
    return t > 0f && u in 0f..1f
}

fun Plan.translate(dx: Float, dy: Float): Plan {
    val d = V2(dx, dy)
    return copy(
        walls = walls.map { it.copy(a = it.a + d, b = it.b + d) },
        items = items.map { it.copy(pos = it.pos + d) },
        notes = notes.map { it.copy(pos = it.pos + d) },
    )
}

/** Moves every wall end that sits on [from] to [to]. */
fun Plan.moveVertex(from: V2, to: V2): Plan = copy(
    walls = walls.map {
        it.copy(
            a = if (it.a.dist(from) < 0.02f) to else it.a,
            b = if (it.b.dist(from) < 0.02f) to else it.b,
        )
    },
)

/** Snaps p so it lines up (horizontally or vertically) with another corner, within tol metres. */
fun snapAxis(p: V2, others: List<V2>, tol: Float = 0.15f): V2 {
    var x = p.x
    var y = p.y
    others.minByOrNull { abs(it.x - p.x) }?.let { if (abs(it.x - p.x) < tol) x = it.x }
    others.minByOrNull { abs(it.y - p.y) }?.let { if (abs(it.y - p.y) < tol) y = it.y }
    return V2(x, y)
}

fun snapToVertex(p: V2, verts: List<V2>, tol: Float): V2 = verts.minByOrNull { it.dist(p) }?.takeIf { it.dist(p) < tol } ?: p

/** Merge two plans side by side; the second one's numbers continue after the first's. */
fun mergePlans(a: Plan, b: Plan): Plan {
    val ba = a.bounds()
    val bb = b.bounds()
    val moved = b.translate(ba.maxX + 1.5f - bb.minX, ba.minY - bb.minY)
    val maxNum = TypeKeys.associateWith { k -> a.items.filter { it.type == k }.maxOfOrNull { it.number } ?: 0 }
    val idShift = newId()
    val wallMap = moved.walls.associate { it.id to (it.id + idShift) }
    return Plan(
        walls = a.walls + moved.walls.map { it.copy(id = wallMap.getValue(it.id)) },
        doors = a.doors + moved.doors.map { it.copy(id = it.id + idShift, wallId = wallMap[it.wallId] ?: it.wallId) },
        items = a.items + moved.items.map { it.copy(id = it.id + idShift, number = it.number + (maxNum[it.type] ?: 0)) },
        notes = a.notes + moved.notes.map { it.copy(id = it.id + idShift) },
    )
}

fun clampDoor(t0: Float, t1: Float): Pair<Float, Float> = max(0f, min(t0, t1)) to min(1f, max(t0, t1))
