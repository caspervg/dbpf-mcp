package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.InputError
import io.github.memo33.scdbpf.S3d
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A frame placed in the scene, with its texture (null when it was not found). */
/** [night]: the night texture, drawn over the lit day texture (see S3dRenderer). */
internal class RenderMesh(val frame: MFrame, val texture: TextureImage?, val night: TextureImage? = null)

/**
 * Orthographic camera. Screen x = scale * (p . right), screen y (down) = scale * (p . down);
 * [toward] points from the scene to the camera.
 */
internal class Camera(val right: DoubleArray, val down: DoubleArray, val toward: DoubleArray, val scale: Double) {
    fun x(v: MVertex) = scale * (v.x * right[0] + v.y * right[1] + v.z * right[2])
    fun y(v: MVertex) = scale * (v.x * down[0] + v.y * down[1] + v.z * down[2])
    fun depth(v: MVertex) = -(v.x * toward[0] + v.y * toward[1] + v.z * toward[2])

    companion object {
        // Yaw and pitch were measured from about 1,800 Maxis BAT meshes in SimCity_1.dat (BAT textures are drawn
        // in screen space, so their UVs give the projection). SC4PIM-X, the plop thumbnail renderer and BAT4Blender
        // use the same angles. The scale halves per zoom from 7 px/m at zoom 5, as in SC4PIM-X; the BAT textures
        // agree at zooms 4 and 5 and are too small at zooms 1 to 3 to measure well.
        private const val GAME_YAW = -22.5
        val GAME_PITCH = doubleArrayOf(30.0, 35.0, 40.0, 45.0, 45.0)
        val GAME_PIXELS_PER_METRE = doubleArrayOf(7.0 / 16, 7.0 / 8, 7.0 / 4, 7.0 / 2, 7.0)

        /** [yaw] turns the camera about the vertical axis from the game's view; [pitch] is the angle below the horizon. */
        fun of(yaw: Double, pitch: Double, scale: Double): Camera {
            val a = Math.toRadians(GAME_YAW + yaw)
            val p = Math.toRadians(pitch)
            val right = doubleArrayOf(cos(a), 0.0, sin(a))
            val toCamera = doubleArrayOf(-sin(a), 0.0, cos(a))      // horizontal, towards the camera
            val down = doubleArrayOf(sin(p) * toCamera[0], -cos(p), sin(p) * toCamera[2])
            val toward = doubleArrayOf(cos(p) * toCamera[0], sin(p), cos(p) * toCamera[2])
            return Camera(right, down, toward, scale)
        }

        fun game(zoom: Int): Camera = of(0.0, GAME_PITCH[zoom - 1], GAME_PIXELS_PER_METRE[zoom - 1])
    }
}

internal class RenderOptions(
    val mode: String,
    val edges: Boolean,
    val background: Int?,
    val supersample: Int,
    val night: Boolean = false,
    /** The terrain hides what is below the ground (Maxis' pylons reach far down). */
    val showUnderground: Boolean = false,
)

internal class RenderStats(var triangles: Int = 0)

internal object S3dRenderer {
    private val SUN = normalize(-1.0, 1.0, 0.0)
    private const val B0 = 0.30
    private const val UNDERGROUND = -0.05
    /**
     * Light at night, from SC4PIM-X's NIGHT_PRESET: ambient + sun + sky on an upward terrain normal,
     * lifted 60 % toward white, times the global night colour 0.5.
     */
    private val NIGHT_LIGHT = doubleArrayOf(0.4255, 0.4321, 0.4357)
    /** Empty pixels around the geometry when the picture size follows the game scale. */
    const val MARGIN = 4

    // Material flags (S3d.MatsFlags ids).
    private const val ALPHA_TEST = 0
    private const val DEPTH_TEST = 1
    private const val BACKFACE_CULLING = 3
    private const val BLENDING = 4
    private const val TEXTURING = 5
    private const val DEPTH_WRITES = 7

    /** Brightness of a face direction, as NAM's baked props: sky light from above and a mild sun term (the sun is in the west at 45 degrees in view 0). */
    fun brightness(nx: Double, ny: Double, nz: Double): Double =
        (0.7 + 0.26 * ny + 0.14 * max(0.0, nx * SUN[0] + ny * SUN[1] + nz * SUN[2])).coerceIn(B0, 1.0)

    /** Screen bounds [minX, minY, maxX, maxY] of the drawn geometry at scale 1, or null when nothing is drawn. */
    fun bounds(meshes: List<RenderMesh>, camera: Camera, options: RenderOptions): DoubleArray? {
        val unit = Camera(camera.right, camera.down, camera.toward, 1.0)
        var b: DoubleArray? = null
        for (mesh in meshes) for (i in mesh.frame.indices) {
            val v = mesh.frame.vertices[i].let { if (options.showUnderground || it.y >= 0) it else it.copy(y = 0.0) }
            val x = unit.x(v)
            val y = unit.y(v)
            b = if (b == null) doubleArrayOf(x, y, x, y) else doubleArrayOf(min(b[0], x), min(b[1], y), max(b[2], x), max(b[3], y))
        }
        return b
    }

    /** Draw into a new image of [width] x [height]; screen point (0, 0) at scale 1 maps to pixel ([originX], [originY]). */
    fun render(
        meshes: List<RenderMesh>,
        camera: Camera,
        options: RenderOptions,
        width: Int,
        height: Int,
        originX: Double,
        originY: Double,
        stats: RenderStats,
    ): BufferedImage {
        if (width * height > 4096 * 4096) throw InputError("The picture would be larger than 4096 x 4096 pixels; give a smaller size")
        val ss = options.supersample
        val w = width * ss
        val h = height * ss
        val cam = Camera(camera.right, camera.down, camera.toward, camera.scale * ss)
        val color = FloatArray(w * h * 4)                     // premultiplied RGBA, 0..1
        val zbuf = DoubleArray(w * h) { Double.POSITIVE_INFINITY }
        options.background?.let { bg ->
            for (i in 0 until w * h) {
                color[4 * i] = ((bg shr 16) and 0xFF) / 255f
                color[4 * i + 1] = ((bg shr 8) and 0xFF) / 255f
                color[4 * i + 2] = (bg and 0xFF) / 255f
                color[4 * i + 3] = 1f
            }
        }
        val ox = originX * ss
        val oy = originY * ss
        val canvas = Canvas(w, h, color, zbuf, cam, ox, oy, options)
        if (options.mode != "wireframe") {
            // Opaque materials first, then blended ones in model order, as the game draws transparent passes last.
            val (blended, opaque) = meshes.partition { options.mode == "textured" && S3dMeshModel.hasFlag(it.frame.material, BLENDING) }
            for (mesh in opaque + blended) canvas.fill(mesh, stats)
        }
        if (options.mode == "wireframe" || options.edges) {
            for (mesh in meshes) canvas.edges(mesh, depthTested = options.mode != "wireframe")
        }
        val out = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val n = (ss * ss).toFloat()
        for (y in 0 until height) for (x in 0 until width) {
            var r = 0f; var g = 0f; var b = 0f; var a = 0f
            for (sy in 0 until ss) for (sx in 0 until ss) {
                val i = 4 * ((y * ss + sy) * w + x * ss + sx)
                r += color[i]; g += color[i + 1]; b += color[i + 2]; a += color[i + 3]
            }
            a /= n
            val argb = if (a <= 0f) 0 else {
                fun c(v: Float) = ((v / n / a) * 255f).roundToInt().coerceIn(0, 255)
                ((a * 255f).roundToInt().coerceIn(0, 255) shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
            }
            out.setRGB(x, y, argb)
        }
        return out
    }

    private class Canvas(
        val w: Int, val h: Int, val color: FloatArray, val zbuf: DoubleArray, val cam: Camera,
        val ox: Double, val oy: Double, val options: RenderOptions,
    ) {
        fun fill(mesh: RenderMesh, stats: RenderStats) {
            val f = mesh.frame
            val m = f.material
            val textured = options.mode == "textured"
            if (textured && m != null && !S3dMeshModel.hasFlag(m, TEXTURING)) return    // the game does not draw it
            val cull = m == null || S3dMeshModel.hasFlag(m, BACKFACE_CULLING)
            val depthTest = m == null || S3dMeshModel.hasFlag(m, DEPTH_TEST)
            val blending = textured && S3dMeshModel.hasFlag(m, BLENDING)
            val depthWrite = !blending || S3dMeshModel.hasFlag(m, DEPTH_WRITES)
            val alphaTest = textured && S3dMeshModel.hasFlag(m, ALPHA_TEST)
            val threshold = ((m?.alphaThreshold()?.toInt() ?: 0) and 0xFFFF) / 65535.0
            val alphaFunc = m?.alphaFunc()?.id() ?: 4
            val material = m?.let { scala.jdk.javaapi.CollectionConverters.asJava(it.materials()).firstOrNull() }
            val repeatU = material == null || material.wrapU().id() != 2
            val repeatV = material == null || material.wrapV().id() != 2
            val bilinear = material != null && material.magFilter().id() == 1
            val tex = mesh.texture
            // Framebuffer-blended materials are glows (flares, lit windows) and stay at full brightness, as in SC4PIM-X.
            val light = if (options.night && !blending) NIGHT_LIGHT else null
            // The game puts the night texture on a second layer in decal mode (cSC4ModelMaker::SwapTexturesByOffset in
            // Open City Builder): night over the lit day colour by night alpha, the day alpha kept, the lights not dimmed.
            // The layer is clamped and not filtered.
            val night = if (textured && tex != null) mesh.night else null
            val sx = DoubleArray(f.vertices.size) { cam.x(f.vertices[it]) + ox }
            val sy = DoubleArray(f.vertices.size) { cam.y(f.vertices[it]) + oy }
            val sz = DoubleArray(f.vertices.size) { cam.depth(f.vertices[it]) }
            for (t in 0 until f.indices.size / 3) {
                val ia = f.indices[3 * t]; val ib = f.indices[3 * t + 1]; val ic = f.indices[3 * t + 2]
                val a = f.vertices[ia]; val b = f.vertices[ib]; val c = f.vertices[ic]
                val n = faceNormal(a, b, c)
                val facing = n[0] * cam.toward[0] + n[1] * cam.toward[1] + n[2] * cam.toward[2]
                if (cull && facing <= 0) continue
                val area = (sx[ib] - sx[ia]) * (sy[ic] - sy[ia]) - (sy[ib] - sy[ia]) * (sx[ic] - sx[ia])
                if (abs(area) < 1e-12) continue
                stats.triangles++
                val shade = if (textured && tex != null) 1.0 else {
                    // Without a texture: grey, lit by face direction (the back side of a face as its front).
                    val s = if (facing < 0) -1.0 else 1.0
                    brightness(s * n[0], s * n[1], s * n[2])
                }
                val x0 = max(0, floor(min(sx[ia], min(sx[ib], sx[ic]))).toInt())
                val x1 = min(w - 1, ceil(max(sx[ia], max(sx[ib], sx[ic]))).toInt())
                val y0 = max(0, floor(min(sy[ia], min(sy[ib], sy[ic]))).toInt())
                val y1 = min(h - 1, ceil(max(sy[ia], max(sy[ib], sy[ic]))).toInt())
                for (py in y0..y1) {
                    val cy = py + 0.5
                    for (px in x0..x1) {
                        val cx = px + 0.5
                        val w0 = ((sx[ib] - cx) * (sy[ic] - cy) - (sy[ib] - cy) * (sx[ic] - cx)) / area
                        val w1 = ((sx[ic] - cx) * (sy[ia] - cy) - (sy[ic] - cy) * (sx[ia] - cx)) / area
                        val w2 = 1 - w0 - w1
                        if (w0 < -1e-9 || w1 < -1e-9 || w2 < -1e-9) continue
                        if (!options.showUnderground && w0 * a.y + w1 * b.y + w2 * c.y < UNDERGROUND) continue
                        val i = py * w + px
                        val depth = w0 * sz[ia] + w1 * sz[ib] + w2 * sz[ic]
                        if (depthTest && depth > zbuf[i] + 1e-6) continue
                        var r: Double; var g: Double; var bl: Double; var alpha: Double
                        if (textured && tex != null) {
                            val u = w0 * a.u + w1 * b.u + w2 * c.u
                            val v = w0 * a.v + w1 * b.v + w2 * c.v
                            val s = sample(tex, u, v, repeatU, repeatV, bilinear)
                            r = s[0]; g = s[1]; bl = s[2]; alpha = s[3]
                        } else {
                            r = 0.59 * shade; g = 0.59 * shade; bl = 0.57 * shade; alpha = 1.0
                        }
                        if (alphaTest && !passes(alphaFunc, alpha, threshold)) continue
                        if (light != null) { r *= light[0]; g *= light[1]; bl *= light[2] }
                        if (night != null) {
                            val n = sample(night, w0 * a.u + w1 * b.u + w2 * c.u, w0 * a.v + w1 * b.v + w2 * c.v, false, false, false)
                            r += (n[0] - r) * n[3]; g += (n[1] - g) * n[3]; bl += (n[2] - bl) * n[3]
                        }
                        if (blending) {
                            blend(i, r, g, bl, alpha, m!!)
                        } else {
                            color[4 * i] = r.toFloat(); color[4 * i + 1] = g.toFloat(); color[4 * i + 2] = bl.toFloat(); color[4 * i + 3] = 1f
                        }
                        if (depthWrite) zbuf[i] = depth
                    }
                }
            }
        }

        fun edges(mesh: RenderMesh, depthTested: Boolean) {
            val f = mesh.frame
            val cull = f.material == null || S3dMeshModel.hasFlag(f.material, BACKFACE_CULLING)
            val width = max(1, options.supersample)
            for (t in 0 until f.indices.size / 3) {
                val ids = f.indices.subList(3 * t, 3 * t + 3)
                val vs = ids.map { f.vertices[it] }
                val n = faceNormal(vs[0], vs[1], vs[2])
                if (cull && n[0] * cam.toward[0] + n[1] * cam.toward[1] + n[2] * cam.toward[2] <= 0) continue
                for (k in 0 until 3) line(vs[k], vs[(k + 1) % 3], width, depthTested)
            }
        }

        private fun line(a: MVertex, b: MVertex, width: Int, depthTested: Boolean) {
            if (!options.showUnderground && a.y < UNDERGROUND && b.y < UNDERGROUND) return
            val ax = cam.x(a) + ox; val ay = cam.y(a) + oy; val az = cam.depth(a)
            val bx = cam.x(b) + ox; val by = cam.y(b) + oy; val bz = cam.depth(b)
            val steps = max(1, ceil(max(abs(bx - ax), abs(by - ay))).toInt())
            val bias = 0.02 * (abs(az) + abs(bz) + 1)
            for (s in 0..steps) {
                val f = s.toDouble() / steps
                val x = ax + (bx - ax) * f
                val y = ay + (by - ay) * f
                val z = az + (bz - az) * f
                for (dy in 0 until width) for (dx in 0 until width) {
                    val px = floor(x).toInt() - width / 2 + dx
                    val py = floor(y).toInt() - width / 2 + dy
                    if (px !in 0 until w || py !in 0 until h) continue
                    val i = py * w + px
                    if (depthTested && z > zbuf[i] + bias) continue
                    color[4 * i] = 0.08f; color[4 * i + 1] = 0.08f; color[4 * i + 2] = 0.09f; color[4 * i + 3] = 1f
                }
            }
        }

        private fun passes(func: Int, alpha: Double, threshold: Double): Boolean = when (func) {
            0 -> false
            1 -> alpha < threshold
            2 -> alpha == threshold
            3 -> alpha <= threshold
            4 -> alpha > threshold
            5 -> alpha != threshold
            6 -> alpha >= threshold
            else -> true
        }

        /** Framebuffer blending with the material's factors; colours here are premultiplied by coverage alpha. */
        private fun blend(i: Int, r: Double, g: Double, b: Double, a: Double, m: S3d.MatsGroup) {
            val dr = color[4 * i].toDouble(); val dg = color[4 * i + 1].toDouble(); val db = color[4 * i + 2].toDouble()
            val da = color[4 * i + 3].toDouble()
            fun factor(id: Int, channel: Int): Double = when (id) {
                0 -> 0.0
                1 -> 1.0
                2 -> doubleArrayOf(r, g, b, a)[channel]
                3 -> 1 - doubleArrayOf(r, g, b, a)[channel]
                4 -> a
                5 -> 1 - a
                8 -> doubleArrayOf(dr, dg, db, da)[channel]
                9 -> 1 - doubleArrayOf(dr, dg, db, da)[channel]
                else -> 1.0
            }
            val src = m.sourceBlend().id()
            val dst = m.destBlend().id()
            val out = doubleArrayOf(r, g, b, a).mapIndexed { ch, s ->
                val d = doubleArrayOf(dr, dg, db, da)[ch]
                (s * factor(src, ch) + d * factor(dst, ch)).coerceIn(0.0, 1.0)
            }
            color[4 * i] = out[0].toFloat(); color[4 * i + 1] = out[1].toFloat(); color[4 * i + 2] = out[2].toFloat()
            color[4 * i + 3] = max(da, a).toFloat()
        }
    }

    /** RGBA 0..1 at (u, v); v = 0 is the top row. */
    fun sample(tex: TextureImage, u: Double, v: Double, repeatU: Boolean, repeatV: Boolean, bilinear: Boolean): DoubleArray {
        fun wrap(t: Double, repeat: Boolean) = if (repeat) t - floor(t) else t.coerceIn(0.0, 1.0)
        val fu = wrap(u, repeatU) * tex.width
        val fv = wrap(v, repeatV) * tex.height
        fun texel(x: Int, y: Int): Int {
            val tx = if (repeatU) Math.floorMod(x, tex.width) else x.coerceIn(0, tex.width - 1)
            val ty = if (repeatV) Math.floorMod(y, tex.height) else y.coerceIn(0, tex.height - 1)
            return tex.argb[ty * tex.width + tx]
        }
        fun rgba(c: Int) = doubleArrayOf(((c shr 16) and 0xFF) / 255.0, ((c shr 8) and 0xFF) / 255.0, (c and 0xFF) / 255.0, ((c ushr 24) and 0xFF) / 255.0)
        if (!bilinear) return rgba(texel(floor(fu).toInt().coerceAtMost(tex.width - 1), floor(fv).toInt().coerceAtMost(tex.height - 1)))
        val x = fu - 0.5
        val y = fv - 0.5
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = x - x0
        val fy = y - y0
        val c = listOf(rgba(texel(x0, y0)), rgba(texel(x0 + 1, y0)), rgba(texel(x0, y0 + 1)), rgba(texel(x0 + 1, y0 + 1)))
        return DoubleArray(4) { k ->
            (c[0][k] * (1 - fx) + c[1][k] * fx) * (1 - fy) + (c[2][k] * (1 - fx) + c[3][k] * fx) * fy
        }
    }
}
