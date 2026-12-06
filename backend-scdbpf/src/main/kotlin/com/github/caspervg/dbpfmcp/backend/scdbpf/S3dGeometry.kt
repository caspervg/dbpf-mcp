package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.S3dTransformSpec
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** p' = m · (p - pivot) + pivot + t, with m a row-major 3x3 matrix. */
internal class Affine(val m: DoubleArray, val pivot: DoubleArray = DoubleArray(3), val t: DoubleArray = DoubleArray(3)) {
    val determinant: Double =
        m[0] * (m[4] * m[8] - m[5] * m[7]) - m[1] * (m[3] * m[8] - m[5] * m[6]) + m[2] * (m[3] * m[7] - m[4] * m[6])

    /** Mirroring transforms turn faces inside out; their triangles get the other winding. */
    val mirrors: Boolean get() = determinant < 0

    fun point(x: Double, y: Double, z: Double): DoubleArray {
        val px = x - pivot[0]
        val py = y - pivot[1]
        val pz = z - pivot[2]
        return doubleArrayOf(
            m[0] * px + m[1] * py + m[2] * pz + pivot[0] + t[0],
            m[3] * px + m[4] * py + m[5] * pz + pivot[1] + t[1],
            m[6] * px + m[7] * py + m[8] * pz + pivot[2] + t[2],
        )
    }

    /** Normals go through the cofactor matrix, which keeps them perpendicular under non-uniform scale. */
    fun normal(x: Double, y: Double, z: Double): DoubleArray {
        val c = doubleArrayOf(
            m[4] * m[8] - m[5] * m[7], m[5] * m[6] - m[3] * m[8], m[3] * m[7] - m[4] * m[6],
            m[2] * m[7] - m[1] * m[8], m[0] * m[8] - m[2] * m[6], m[1] * m[6] - m[0] * m[7],
            m[1] * m[5] - m[2] * m[4], m[2] * m[3] - m[0] * m[5], m[0] * m[4] - m[1] * m[3],
        )
        val s = if (determinant < 0) -1.0 else 1.0
        return normalize(
            s * (c[0] * x + c[1] * y + c[2] * z),
            s * (c[3] * x + c[4] * y + c[5] * z),
            s * (c[6] * x + c[7] * y + c[8] * z),
        )
    }

    fun vertex(v: MVertex): MVertex {
        val p = point(v.x, v.y, v.z)
        val n = normal(v.nx, v.ny, v.nz)
        return v.copy(x = p[0], y = p[1], z = p[2], nx = n[0], ny = n[1], nz = n[2])
    }

    /** First this, then [next]. */
    fun then(next: Affine): Affine {
        val a = next.m
        val b = m
        val product = DoubleArray(9) { i -> (0 until 3).sumOf { k -> a[i / 3 * 3 + k] * b[k * 3 + i % 3] } }
        val origin = point(0.0, 0.0, 0.0)
        return Affine(product, DoubleArray(3), next.point(origin[0], origin[1], origin[2]))
    }

    companion object {
        val IDENTITY = Affine(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))

        fun of(spec: S3dTransformSpec?): Affine {
            if (spec == null) return IDENTITY
            val s = spec.scale
            val scale = when (s?.size) {
                null -> doubleArrayOf(1.0, 1.0, 1.0)
                1 -> DoubleArray(3) { s[0] }
                3 -> s.toDoubleArray()
                else -> throw InputError("transform.scale must be one number or [x, y, z]")
            }
            val rotate = vector(spec.rotate, "transform.rotate") ?: DoubleArray(3)
            val translate = vector(spec.translate, "transform.translate") ?: DoubleArray(3)
            val pivot = vector(spec.pivot, "transform.pivot") ?: DoubleArray(3)
            if ((scale + rotate + translate + pivot).any { !it.isFinite() }) throw InputError("transform values must be finite")
            var m = doubleArrayOf(scale[0], 0.0, 0.0, 0.0, scale[1], 0.0, 0.0, 0.0, scale[2])
            m = multiply(rotationX(rotate[0]), m)
            m = multiply(rotationY(rotate[1]), m)
            m = multiply(rotationZ(rotate[2]), m)
            return Affine(m, pivot, translate)
        }

        /** RKT1 rotation slot [quarterTurns]: (x, z) -> (-z, x) per turn, as Maxis' and NAM's turned model families. */
        fun quarterTurns(quarterTurns: Int): Affine = Affine(rotationY(-90.0 * Math.floorMod(quarterTurns, 4)))

        fun translation(x: Double, y: Double, z: Double): Affine = Affine(IDENTITY.m, DoubleArray(3), doubleArrayOf(x, y, z))

        /** Linear interpolation of two transform specs, component by component. */
        fun lerp(a: S3dTransformSpec?, b: S3dTransformSpec?, f: Double): S3dTransformSpec {
            fun mix(x: List<Double>?, y: List<Double>?, default: Double): List<Double>? {
                if (x == null && y == null) return null
                val xs = expand(x, default)
                val ys = expand(y, default)
                return List(3) { xs[it] + (ys[it] - xs[it]) * f }
            }
            return S3dTransformSpec(
                scale = mix(a?.scale, b?.scale, 1.0),
                rotate = mix(a?.rotate, b?.rotate, 0.0),
                translate = mix(a?.translate, b?.translate, 0.0),
                pivot = mix(a?.pivot, b?.pivot, 0.0),
            )
        }

        private fun expand(v: List<Double>?, default: Double): List<Double> = when (v?.size) {
            null -> List(3) { default }
            1 -> List(3) { v[0] }
            else -> v
        }

        private fun vector(v: List<Double>?, name: String): DoubleArray? {
            if (v == null) return null
            if (v.size != 3) throw InputError("$name must be [x, y, z]")
            return v.toDoubleArray()
        }

        /** Exact values at quarter turns, so 90-degree turns add no float noise. */
        private fun cosSin(degrees: Double): Pair<Double, Double> {
            val d = ((degrees % 360.0) + 360.0) % 360.0
            return when (d) {
                0.0 -> 1.0 to 0.0
                90.0 -> 0.0 to 1.0
                180.0 -> -1.0 to 0.0
                270.0 -> 0.0 to -1.0
                else -> Math.toRadians(d).let { cos(it) to sin(it) }
            }
        }

        private fun rotationX(deg: Double): DoubleArray = cosSin(deg).let { (c, s) -> doubleArrayOf(1.0, 0.0, 0.0, 0.0, c, -s, 0.0, s, c) }

        /** As transform_s3d: x' = x cos + z sin, z' = -x sin + z cos. */
        private fun rotationY(deg: Double): DoubleArray = cosSin(deg).let { (c, s) -> doubleArrayOf(c, 0.0, s, 0.0, 1.0, 0.0, -s, 0.0, c) }

        private fun rotationZ(deg: Double): DoubleArray = cosSin(deg).let { (c, s) -> doubleArrayOf(c, -s, 0.0, s, c, 0.0, 0.0, 0.0, 1.0) }

        private fun multiply(a: DoubleArray, b: DoubleArray): DoubleArray =
            DoubleArray(9) { i -> (0 until 3).sumOf { k -> a[i / 3 * 3 + k] * b[k * 3 + i % 3] } }
    }
}

internal fun normalize(x: Double, y: Double, z: Double): DoubleArray {
    val l = sqrt(x * x + y * y + z * z)
    return if (l < 1e-12) doubleArrayOf(0.0, 0.0, 0.0) else doubleArrayOf(x / l, y / l, z / l)
}

internal fun faceNormal(a: MVertex, b: MVertex, c: MVertex): DoubleArray {
    val ux = b.x - a.x; val uy = b.y - a.y; val uz = b.z - a.z
    val vx = c.x - a.x; val vy = c.y - a.y; val vz = c.z - a.z
    return normalize(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx)
}

internal fun lerpVertex(a: MVertex, b: MVertex, f: Double): MVertex {
    fun l(p: Double, q: Double) = p + (q - p) * f
    return MVertex(l(a.x, b.x), l(a.y, b.y), l(a.z, b.z), l(a.u, b.u), l(a.v, b.v), l(a.nx, b.nx), l(a.ny, b.ny), l(a.nz, b.nz))
}

internal object S3dGeometry {
    /** Apply [affine] to a frame and keep the front sides in front when it mirrors. */
    fun transform(frame: MFrame, affine: Affine): MFrame = MFrame(
        frame.vertices.map(affine::vertex),
        if (affine.mirrors) flipWinding(frame.indices) else frame.indices,
        frame.material,
    )

    fun flipWinding(indices: List<Int>): List<Int> =
        (0 until indices.size / 3).flatMap { t -> listOf(indices[3 * t], indices[3 * t + 2], indices[3 * t + 1]) }

    /** Keep the part of the frame where lo <= coordinate [axis] <= hi; triangles crossing a plane are cut. */
    fun clip(frame: MFrame, axis: Int, lo: Double?, hi: Double?): MFrame {
        fun coord(v: MVertex) = when (axis) { 0 -> v.x; 1 -> v.y; else -> v.z }
        val vertices = frame.vertices.toMutableList()
        val indices = ArrayList<Int>()
        for (t in 0 until frame.indices.size / 3) {
            var polygon = frame.indices.subList(3 * t, 3 * t + 3).map { frame.vertices[it] }
            if (lo != null) polygon = clipPolygon(polygon) { coord(it) - lo }
            if (hi != null) polygon = clipPolygon(polygon) { hi - coord(it) }
            if (polygon.size < 3) continue
            val original = frame.indices.subList(3 * t, 3 * t + 3)
            val ids = polygon.map { v ->
                original.firstOrNull { frame.vertices[it] === v } ?: run { vertices += v; vertices.size - 1 }
            }
            for (k in 1 until ids.size - 1) indices += listOf(ids[0], ids[k], ids[k + 1])
        }
        return compact(MFrame(vertices, indices, frame.material))
    }

    /** Sutherland-Hodgman against one plane; [inside] is >= 0 on the kept side. */
    private fun clipPolygon(polygon: List<MVertex>, inside: (MVertex) -> Double): List<MVertex> {
        val out = ArrayList<MVertex>()
        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[(i + 1) % polygon.size]
            val da = inside(a)
            val db = inside(b)
            if (da >= 0) out += a
            if ((da >= 0) != (db >= 0)) out += lerpVertex(a, b, da / (da - db))
        }
        return out
    }

    /** Drop vertices that no triangle uses. */
    fun compact(frame: MFrame): MFrame {
        val remap = HashMap<Int, Int>()
        val vertices = ArrayList<MVertex>()
        val indices = frame.indices.map { i -> remap.getOrPut(i) { vertices += frame.vertices[i]; vertices.size - 1 } }
        return MFrame(vertices, indices, frame.material)
    }

    /** Ear clipping of a simple polygon [[x, z], ...]; returns triangles counter-clockwise seen from above (+y). */
    fun triangulate(points: List<DoubleArray>): List<Int> {
        val n = points.size
        if (n < 3) return emptyList()
        // Seen from above with x east and z south, counter-clockwise has a negative shoelace sum in (x, z).
        val area = (0 until n).sumOf { i -> points[i][0] * points[(i + 1) % n][1] - points[(i + 1) % n][0] * points[i][1] }
        val order = if (area < 0) (0 until n).toMutableList() else (n - 1 downTo 0).toMutableList()
        val out = ArrayList<Int>()
        fun cross(a: DoubleArray, b: DoubleArray, c: DoubleArray) = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
        var guard = 0
        while (order.size > 3 && guard++ < n * n) {
            var clipped = false
            for (i in order.indices) {
                val ia = order[(i + order.size - 1) % order.size]
                val ib = order[i]
                val ic = order[(i + 1) % order.size]
                val a = points[ia]; val b = points[ib]; val c = points[ic]
                if (cross(a, b, c) >= 0) continue          // reflex or flat corner
                val contains = order.any { j ->
                    j != ia && j != ib && j != ic && points[j].let { p ->
                        cross(a, b, p) < 0 && cross(b, c, p) < 0 && cross(c, a, p) < 0
                    }
                }
                if (contains) continue
                out += listOf(ia, ib, ic)
                order.removeAt(i)
                clipped = true
                break
            }
            if (!clipped) throw InputError("The outline is not a simple polygon")
        }
        if (order.size == 3) out += order
        return out
    }

    fun near(a: Double, b: Double) = abs(a - b) < 1e-9
}
