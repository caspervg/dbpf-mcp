package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.S3dKeyframeSpec
import com.github.caspervg.dbpfmcp.core.S3dMaterialSpec
import com.github.caspervg.dbpfmcp.core.S3dMeshSpec
import com.github.caspervg.dbpfmcp.core.S3dModelSpec
import com.github.caspervg.dbpfmcp.core.S3dPartSpec
import com.github.caspervg.dbpfmcp.core.S3dTransformSpec
import com.github.caspervg.dbpfmcp.core.S3dUvSpec
import io.github.memo33.scdbpf.S3d
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A texture that build_s3d writes next to the models. */
internal class BuiltTexture(val instance: Long, val png: ByteArray, val format: String)

/** Material of a spec: an S3D material and, for a colour, its row in the generated atlas. */
private class MaterialDef(val key: String, val mats: S3d.MatsGroup, val colorRow: Int?)

/** Geometry of one mesh before animation and rotation, in model space. */
private class Geometry(val vertices: List<MVertex>, val indices: List<Int>)

/** Builds models from an S3dModelSpec; one call of [model] per zoom and rotation slot. */
internal class S3dBuilder(
    private val spec: S3dModelSpec,
    private val baseDirectory: Path,
    private val atlasTexture: Long?,
    private val warnings: MutableList<String>,
) {
    private val colors = spec.materials.filterValues { it.color != null }.keys.toList()
    private val materials: MutableMap<String, MaterialDef> = LinkedHashMap(spec.materials.mapValues { (key, m) -> materialDef(key, m) })
    private val frameCount = spec.animation?.frames ?: 1
    private val meshes: List<Pair<S3dMeshSpec, Geometry>>

    init {
        if (frameCount !in 1..10000) throw InputError("animation.frames must be between 1 and 10000")
        val fromSpec = spec.meshes.mapIndexed { index, mesh ->
            if (mesh.material !in materials) throw InputError("Mesh ${mesh.name ?: index} uses unknown material ${mesh.material}")
            if (mesh.minZoom !in 1..5) throw InputError("Mesh ${mesh.name ?: index}: minZoom must be between 1 and 5")
            if (mesh.parts.isEmpty()) throw InputError("Mesh ${mesh.name ?: index} has no parts")
            mesh to meshGeometry(mesh, index)
        }
        val fromObj = spec.obj?.let { obj ->
            val chunks = ObjFormat.read(resolve(obj.path)).groupBy { it.material ?: "default" }
            chunks.map { (name, list) ->
                if (name !in materials) {
                    // export_s3d_obj names materials tex_<instance>: such a name maps back to its texture.
                    val id = Regex("tex_([0-9A-Fa-f]{8})").matchEntire(name)?.groupValues?.get(1)
                        ?: throw InputError("OBJ material $name has no entry in model.materials")
                    materials[name] = materialDef(name, S3dMaterialSpec(texture = id, alpha = "cutout", backfaceCulling = false))
                }
                var vertices = emptyList<MVertex>()
                var indices = emptyList<Int>()
                list.forEach { c -> indices = indices + c.indices.map { it + vertices.size }; vertices = vertices + c.vertices }
                val affine = Affine.of(obj.transform)
                val frame = S3dGeometry.transform(MFrame(vertices, indices, null), affine)
                S3dMeshSpec(name = name, material = name, parts = emptyList(), minZoom = obj.minZoom) to Geometry(frame.vertices, frame.indices)
            }
        } ?: emptyList()
        meshes = fromSpec + fromObj
        if (meshes.isEmpty()) throw InputError("The model needs at least one mesh or an obj import")
        if (colors.isNotEmpty() && atlasTexture == null) {
            throw InputError("Materials with a colour need atlasTexture: the FSH instance of the generated brightness atlas")
        }
    }

    /** The model of zoom [zoom] (1-5, or null for one model for every zoom) turned to RKT1 rotation slot [rotation]. */
    fun model(zoom: Int?, rotation: Int): MModel {
        val slot = Affine.quarterTurns(rotation)
        val included = meshes.filter { (mesh, _) -> zoom == null || zoom >= mesh.minZoom }
        if (included.isEmpty()) throw InputError("No mesh is shown at zoom $zoom; lower a minZoom")
        val out = included.map { (mesh, geometry) ->
            val keys = keyframes(mesh)
            val frames = (0 until frameCount).map { f ->
                val key = keys.lastOrNull { it.frame <= f } ?: keys.first()
                val next = keys.firstOrNull { it.frame > f }
                val transform = if (next == null || key.frame > f) key.transform
                else Affine.lerp(key.transform, next.transform, (f - key.frame).toDouble() / (next.frame - key.frame))
                val material = materials.getValue(materialAt(mesh, keys, f))
                var frame = S3dGeometry.transform(MFrame(geometry.vertices, geometry.indices, material.mats), Affine.of(transform))
                frame = S3dGeometry.transform(frame, slot)
                val row = material.colorRow
                frame = if (row != null) bake(frame, row) else {
                    val offset = keys.lastOrNull { it.frame <= f && it.uvOffset != null }?.uvOffset
                    if (offset == null) frame else {
                        if (offset.size != 2) throw InputError("uvOffset must be [u, v]")
                        frame.copy(vertices = frame.vertices.map { it.copy(u = it.u + offset[0], v = it.v + offset[1]) })
                    }
                }
                frame
            }
            MMesh(mesh.name, 0, frames)
        }
        val animation = spec.animation
        val playMode = when (animation?.playMode ?: "loop") {
            "loop" -> S3dMeshModel.PLAY_LOOP
            "pingpong" -> S3dMeshModel.PLAY_PINGPONG
            "once" -> S3dMeshModel.PLAY_ONCE
            else -> throw InputError("animation.playMode must be loop, pingpong or once")
        }
        // A static model gets Maxis' static header (30 frames per second, looping).
        return MModel(out, frameCount, animation?.frameRate ?: 30, playMode, 0f)
    }

    /** The colour atlas and the PNG textures of the materials. */
    fun textures(): List<BuiltTexture> {
        val out = ArrayList<BuiltTexture>()
        if (colors.isNotEmpty()) out += BuiltTexture(atlasTexture!!, png(atlasImage()), "A0R8G8B8")
        spec.materials.forEach { (key, m) ->
            val png = m.png ?: return@forEach
            val instance = m.texture?.let { parseId(it, "materials.$key.texture") }
                ?: throw InputError("Material $key has a png but no texture instance")
            val file = resolve(png)
            if (!Files.isRegularFile(file)) throw InputError("PNG file does not exist: $file")
            val format = m.pngFormat ?: when (m.alpha) {
                "opaque" -> "Dxt1"
                "cutout" -> "Dxt3"
                else -> "A8R8G8B8"
            }
            out += BuiltTexture(instance, Files.readAllBytes(file), format)
        }
        return out
    }

    private fun materialAt(mesh: S3dMeshSpec, keys: List<Key>, frame: Int): String {
        val name = keys.lastOrNull { it.frame <= frame && it.material != null }?.material ?: mesh.material
        if (name !in materials) throw InputError("Mesh ${mesh.name}: keyframe material $name is not in model.materials")
        return name
    }

    private class Key(val frame: Int, val transform: S3dTransformSpec?, val uvOffset: List<Double>?, val material: String?)

    private fun keyframes(mesh: S3dMeshSpec): List<Key> {
        val specs: List<S3dKeyframeSpec> = mesh.keyframes ?: return listOf(Key(0, null, null, null))
        if (specs.isEmpty()) return listOf(Key(0, null, null, null))
        if (spec.animation == null) throw InputError("Mesh ${mesh.name}: keyframes need model.animation")
        val sorted = specs.sortedBy { it.frame }
        if (sorted.any { it.frame !in 0 until frameCount } || sorted.zipWithNext().any { (a, b) -> a.frame == b.frame }) {
            throw InputError("Mesh ${mesh.name}: keyframe frames must be distinct and between 0 and ${frameCount - 1}")
        }
        return sorted.map { Key(it.frame, it.transform, it.uvOffset, it.material) }
    }

    /** Colour materials: the brightness of each vertex direction picks a column of the material's ramp row. */
    private fun bake(frame: MFrame, row: Int): MFrame {
        val height = atlasHeight()
        return frame.copy(vertices = frame.vertices.map { v ->
            val b = S3dRenderer.brightness(v.nx, v.ny, v.nz)
            val f = (b - B0) / (1 - B0)
            v.copy(u = (PAD + f * (ATLAS_WIDTH - 2 * PAD - 1) + 0.5) / ATLAS_WIDTH, v = (ROW_HEIGHT * row + ROW_HEIGHT / 2.0) / height)
        })
    }

    private fun atlasHeight(): Int {
        var h = 4
        while (h < ROW_HEIGHT * colors.size) h *= 2
        return h
    }

    private fun atlasImage(): BufferedImage {
        val image = BufferedImage(ATLAS_WIDTH, atlasHeight(), BufferedImage.TYPE_INT_RGB)
        colors.forEachIndexed { row, key ->
            val rgb = parseColor(spec.materials.getValue(key).color!!, "materials.$key.color")
            for (x in 0 until ATLAS_WIDTH) {
                val b = B0 + (1 - B0) * ((x - PAD).toDouble() / (ATLAS_WIDTH - 2 * PAD - 1)).coerceIn(0.0, 1.0)
                fun c(shift: Int) = (((rgb shr shift) and 0xFF) * b).toInt().coerceIn(0, 255)
                val pixel = (c(16) shl 16) or (c(8) shl 8) or c(0)
                for (y in 0 until ROW_HEIGHT) image.setRGB(x, ROW_HEIGHT * row + y, pixel)
            }
        }
        return image
    }

    private fun materialDef(key: String, m: S3dMaterialSpec): MaterialDef {
        if ((m.texture == null) == (m.color == null)) throw InputError("Material $key needs exactly one of texture or color")
        val row = if (m.color != null) colors.indexOf(key) else null
        val texture = if (m.color != null) atlasTexture ?: 0L else parseId(m.texture!!, "materials.$key.texture")
        // Flag ids: 0 alpha test, 1 depth test, 3 backface culling, 4 blending, 5 texturing, 7 depth writes.
        var flags = (1L shl 1) or (1L shl 5)
        if (m.backfaceCulling) flags = flags or (1L shl 3)
        var source = 1
        var destination = 0
        when (m.alpha) {
            "opaque" -> flags = flags or (1L shl 7)
            "cutout" -> flags = flags or (1L shl 0) or (1L shl 7)       // as Maxis' BAT models
            "blend" -> { flags = flags or (1L shl 0) or (1L shl 4); source = 4; destination = 5 }
            else -> throw InputError("Material $key: alpha must be opaque, cutout or blend")
        }
        val wrap = when (if (m.color != null) "clamp" else m.wrap) {
            "repeat" -> 3
            "clamp" -> 2
            else -> throw InputError("Material $key: wrap must be repeat or clamp")
        }
        val filter = when (m.filter) {
            "bilinear" -> 1
            "nearest" -> 0
            else -> throw InputError("Material $key: filter must be bilinear or nearest")
        }
        val material = S3d.Material(
            texture.toInt(), S3dMeshModel.wrapMode(wrap), S3dMeshModel.wrapMode(wrap),
            S3dMeshModel.magFilter(filter), S3dMeshModel.minFilter(filter), 0, 0, scala.Option.apply(m.name),
        )
        val mats = S3d.MatsGroup(
            S3dMeshModel.flags(flags), S3dMeshModel.matsFunc(4), S3dMeshModel.matsFunc(3),
            S3dMeshModel.matsBlend(source), S3dMeshModel.matsBlend(destination),
            (if (m.alpha == "blend") 0 else 0x7FFF).toShort(), 0, 0.toByte(), S3dMeshModel.seq(listOf(material)),
        )
        return MaterialDef(key, mats, row)
    }

    // ---------------------------------------------------------------- geometry

    private fun meshGeometry(mesh: S3dMeshSpec, index: Int): Geometry {
        val vertices = ArrayList<MVertex>()
        val indices = ArrayList<Int>()
        val meshAffine = Affine.of(mesh.transform)
        mesh.parts.forEachIndexed { p, part ->
            val where = "Mesh ${mesh.name ?: index} part $p"
            var frame = generate(part, where)
            frame = S3dGeometry.transform(frame, Affine.of(part.transform).then(meshAffine))
            frame = applyUv(frame, part, where)
            indices += frame.indices.map { it + vertices.size }
            vertices += frame.vertices
        }
        if (indices.isEmpty()) throw InputError("Mesh ${mesh.name ?: index} has no faces")
        return Geometry(vertices, indices)
    }

    private fun generate(part: S3dPartSpec, where: String): MFrame = when (part) {
        is S3dPartSpec.Box -> box(part, where)
        is S3dPartSpec.Cylinder -> cylinder(part, where)
        is S3dPartSpec.Prism -> prism(part, where)
        is S3dPartSpec.Quad -> quad(part, where)
        is S3dPartSpec.Triangles -> triangles(part, where)
        is S3dPartSpec.Obj -> obj(part)
    }

    private fun box(part: S3dPartSpec.Box, where: String): MFrame {
        val lo = vec(part.min, "$where min")
        val hi = vec(part.max, "$where max")
        if ((0 until 3).any { lo[it] >= hi[it] }) throw InputError("$where: box min must be below max on every axis")
        val unknown = part.skip - setOf("top", "bottom", "north", "south", "west", "east")
        if (unknown.isNotEmpty()) throw InputError("$where: unknown faces in skip: $unknown")
        val (x0, y0, z0) = lo.toList()
        val (x1, y1, z1) = hi.toList()
        val faces = mapOf(
            // top-left, bottom-left, bottom-right, top-right, seen from outside; v = 0 is the top of the texture.
            "top" to listOf(doubleArrayOf(x0, y1, z0), doubleArrayOf(x0, y1, z1), doubleArrayOf(x1, y1, z1), doubleArrayOf(x1, y1, z0)),
            "bottom" to listOf(doubleArrayOf(x0, y0, z1), doubleArrayOf(x0, y0, z0), doubleArrayOf(x1, y0, z0), doubleArrayOf(x1, y0, z1)),
            "south" to listOf(doubleArrayOf(x0, y1, z1), doubleArrayOf(x0, y0, z1), doubleArrayOf(x1, y0, z1), doubleArrayOf(x1, y1, z1)),
            "north" to listOf(doubleArrayOf(x1, y1, z0), doubleArrayOf(x1, y0, z0), doubleArrayOf(x0, y0, z0), doubleArrayOf(x0, y1, z0)),
            "east" to listOf(doubleArrayOf(x1, y1, z1), doubleArrayOf(x1, y0, z1), doubleArrayOf(x1, y0, z0), doubleArrayOf(x1, y1, z0)),
            "west" to listOf(doubleArrayOf(x0, y1, z0), doubleArrayOf(x0, y0, z0), doubleArrayOf(x0, y0, z1), doubleArrayOf(x0, y1, z1)),
        )
        val vertices = ArrayList<MVertex>()
        val indices = ArrayList<Int>()
        for ((name, c) in faces) {
            if (name in part.skip) continue
            addQuad(vertices, indices, c, UNIT_QUAD)
        }
        return MFrame(vertices, indices, null)
    }

    private fun cylinder(part: S3dPartSpec.Cylinder, where: String): MFrame {
        val from = vec(part.from, "$where from")
        val to = vec(part.to, "$where to")
        val r0 = part.radius
        val r1 = part.radiusTop ?: part.radius
        if (r0 < 0 || r1 < 0 || r0 + r1 <= 0) throw InputError("$where: radii must be >= 0 and not both 0")
        if (part.segments !in 3..256) throw InputError("$where: segments must be between 3 and 256")
        val axis = doubleArrayOf(to[0] - from[0], to[1] - from[1], to[2] - from[2])
        val length = sqrt(axis.sumOf { it * it })
        if (length < 1e-9) throw InputError("$where: from and to must differ")
        val a = normalize(axis[0], axis[1], axis[2])
        val helper = if (abs(a[1]) < 0.9) doubleArrayOf(0.0, 1.0, 0.0) else doubleArrayOf(1.0, 0.0, 0.0)
        val e1 = normalize(helper[1] * a[2] - helper[2] * a[1], helper[2] * a[0] - helper[0] * a[2], helper[0] * a[1] - helper[1] * a[0])
        val e2 = doubleArrayOf(e1[1] * a[2] - e1[2] * a[1], e1[2] * a[0] - e1[0] * a[2], e1[0] * a[1] - e1[1] * a[0])
        fun point(r: Double, t: Double, along: Double) = DoubleArray(3) { k ->
            from[k] + a[k] * along + r * (cos(t) * e1[k] + sin(t) * e2[k])
        }
        fun radial(t: Double): DoubleArray {
            val slope = (r0 - r1) / length                    // a cone leans its normals towards the narrow end
            val d = DoubleArray(3) { k -> cos(t) * e1[k] + sin(t) * e2[k] + slope * a[k] }
            return normalize(d[0], d[1], d[2])
        }
        val n = part.segments
        val vertices = ArrayList<MVertex>()
        val indices = ArrayList<Int>()
        for (k in 0 until n) {
            val t0 = 2 * PI * k / n
            val t1 = 2 * PI * (k + 1) / n
            val corners = listOf(point(r1, t0, length), point(r0, t0, 0.0), point(r0, t1, 0.0), point(r1, t1, length))
            val uvs = listOf(doubleArrayOf(k.toDouble() / n, 0.0), doubleArrayOf(k.toDouble() / n, 1.0),
                doubleArrayOf((k + 1.0) / n, 1.0), doubleArrayOf((k + 1.0) / n, 0.0))
            val normals = if (part.smooth) listOf(radial(t0), radial(t0), radial(t1), radial(t1))
            else radial((t0 + t1) / 2).let { listOf(it, it, it, it) }
            addQuad(vertices, indices, corners, uvs, normals)
        }
        if (part.caps) {
            for ((r, along, sign) in listOf(Triple(r1, length, 1.0), Triple(r0, 0.0, -1.0))) {
                if (r <= 0) continue
                val normal = DoubleArray(3) { sign * a[it] }
                val centre = vertices.size
                vertices += point(0.0, 0.0, along).let { MVertex(it[0], it[1], it[2], 0.5, 0.5, normal[0], normal[1], normal[2]) }
                for (k in 0 until n) {
                    val t = 2 * PI * k / n
                    val p = point(r, t, along)
                    vertices += MVertex(p[0], p[1], p[2], 0.5 + 0.5 * cos(t), 0.5 + 0.5 * sin(t), normal[0], normal[1], normal[2])
                }
                for (k in 0 until n) orient(vertices, indices, centre, centre + 1 + k, centre + 1 + (k + 1) % n)
            }
        }
        return MFrame(vertices, indices, null)
    }

    private fun prism(part: S3dPartSpec.Prism, where: String): MFrame {
        val outline = part.outline.mapIndexed { i, p ->
            if (p.size != 2) throw InputError("$where: outline point $i must be [x, z]")
            p.toDoubleArray()
        }
        if (outline.size < 3) throw InputError("$where: the outline needs at least 3 points")
        if (part.top <= part.bottom) throw InputError("$where: top must be above bottom")
        val n = outline.size
        val area = (0 until n).sumOf { i -> outline[i][0] * outline[(i + 1) % n][1] - outline[(i + 1) % n][0] * outline[i][1] }
        val vertices = ArrayList<MVertex>()
        val indices = ArrayList<Int>()
        for (i in 0 until n) {
            val p = outline[i]
            val q = outline[(i + 1) % n]
            val dx = q[0] - p[0]
            val dz = q[1] - p[1]
            val normal = if (area < 0) normalize(-dz, 0.0, dx) else normalize(dz, 0.0, -dx)
            val corners = listOf(doubleArrayOf(p[0], part.top, p[1]), doubleArrayOf(p[0], part.bottom, p[1]),
                doubleArrayOf(q[0], part.bottom, q[1]), doubleArrayOf(q[0], part.top, q[1]))
            addQuad(vertices, indices, corners, UNIT_QUAD, List(4) { normal })
        }
        if (part.caps) {
            val triangles = S3dGeometry.triangulate(outline)
            val minX = outline.minOf { it[0] }; val maxX = outline.maxOf { it[0] }
            val minZ = outline.minOf { it[1] }; val maxZ = outline.maxOf { it[1] }
            for ((y, ny) in listOf(part.top to 1.0, part.bottom to -1.0)) {
                val base = vertices.size
                outline.forEach { p ->
                    vertices += MVertex(p[0], y, p[1], (p[0] - minX) / (maxX - minX).coerceAtLeast(1e-9),
                        (p[1] - minZ) / (maxZ - minZ).coerceAtLeast(1e-9), 0.0, ny, 0.0)
                }
                for (t in 0 until triangles.size / 3) orient(vertices, indices, base + triangles[3 * t], base + triangles[3 * t + 1], base + triangles[3 * t + 2])
            }
        }
        return MFrame(vertices, indices, null)
    }

    private fun quad(part: S3dPartSpec.Quad, where: String): MFrame {
        if (part.corners.size != 4) throw InputError("$where: a quad needs 4 corners")
        val corners = part.corners.mapIndexed { i, c -> vec(c, "$where corner $i") }
        val uvs = (part.uvs ?: listOf(listOf(0.0, 0.0), listOf(1.0, 0.0), listOf(1.0, 1.0), listOf(0.0, 1.0))).also {
            if (it.size != 4 || it.any { uv -> uv.size != 2 }) throw InputError("$where: uvs must be four [u, v] pairs")
        }
        val vs = corners.zip(uvs).map { (p, uv) -> MVertex(p[0], p[1], p[2], uv[0], uv[1]) }
        val n = faceNormal(vs[0], vs[1], vs[2])
        val front = vs.map { it.copy(nx = n[0], ny = n[1], nz = n[2]) }
        val vertices = ArrayList(front)
        val indices = arrayListOf(0, 1, 2, 0, 2, 3)
        if (part.doubleSided) {
            vertices += front.map { it.copy(nx = -n[0], ny = -n[1], nz = -n[2]) }
            indices += listOf(4, 6, 5, 4, 7, 6)
        }
        return MFrame(vertices, indices, null)
    }

    private fun triangles(part: S3dPartSpec.Triangles, where: String): MFrame {
        val vs = part.vertices.mapIndexed { i, v ->
            if (v.size != 5) throw InputError("$where: vertex $i must be [x, y, z, u, v]")
            MVertex(v[0], v[1], v[2], v[3], v[4])
        }
        if (part.indices.size % 3 != 0 || part.indices.any { it !in vs.indices }) {
            throw InputError("$where: indices must be a triangle list of vertex indices")
        }
        return MFrame(smoothNormals(vs, part.indices), part.indices, null)
    }

    private fun obj(part: S3dPartSpec.Obj): MFrame {
        val chunks = ObjFormat.read(resolve(part.path)).filter { c ->
            (part.objects == null || c.objectName in part.objects!! || c.groupName in part.objects!!) &&
                (part.objMaterial == null || c.material == part.objMaterial)
        }
        if (chunks.isEmpty()) throw InputError("No faces in ${part.path} match the objects/objMaterial filters")
        val vertices = ArrayList<MVertex>()
        val indices = ArrayList<Int>()
        chunks.forEach { c -> indices += c.indices.map { it + vertices.size }; vertices += c.vertices }
        return MFrame(vertices, indices, null)
    }

    /** Vertex normals averaged over the faces that share the vertex (area-weighted). */
    private fun smoothNormals(vs: List<MVertex>, indices: List<Int>): List<MVertex> {
        val sums = Array(vs.size) { DoubleArray(3) }
        for (t in 0 until indices.size / 3) {
            val (a, b, c) = Triple(vs[indices[3 * t]], vs[indices[3 * t + 1]], vs[indices[3 * t + 2]])
            val ux = b.x - a.x; val uy = b.y - a.y; val uz = b.z - a.z
            val vx = c.x - a.x; val vy = c.y - a.y; val vz = c.z - a.z
            val n = doubleArrayOf(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx)
            for (k in 0 until 3) for (j in 0 until 3) sums[indices[3 * t + k]][j] += n[j]
        }
        return vs.mapIndexed { i, v -> normalize(sums[i][0], sums[i][1], sums[i][2]).let { v.copy(nx = it[0], ny = it[1], nz = it[2]) } }
    }

    /** Add two triangles over four corners; the winding follows the normals (outward faces are the front). */
    private fun addQuad(
        vertices: MutableList<MVertex>, indices: MutableList<Int>, corners: List<DoubleArray>, uvs: List<DoubleArray>,
        normals: List<DoubleArray>? = null,
    ) {
        val base = vertices.size
        val ns = normals ?: run {
            val a = corners[0]; val b = corners[1]; val c = corners[2]
            val n = normalize(
                (b[1] - a[1]) * (c[2] - a[2]) - (b[2] - a[2]) * (c[1] - a[1]),
                (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2]),
                (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]),
            )
            List(4) { n }
        }
        corners.forEachIndexed { k, p -> vertices += MVertex(p[0], p[1], p[2], uvs[k][0], uvs[k][1], ns[k][0], ns[k][1], ns[k][2]) }
        orient(vertices, indices, base, base + 1, base + 2)
        orient(vertices, indices, base, base + 2, base + 3)
    }

    /** Add triangle (a, b, c) wound so that its geometric normal agrees with its vertex normals. */
    private fun orient(vertices: List<MVertex>, indices: MutableList<Int>, a: Int, b: Int, c: Int) {
        val g = faceNormal(vertices[a], vertices[b], vertices[c])
        val n = listOf(vertices[a], vertices[b], vertices[c]).fold(DoubleArray(3)) { s, v -> doubleArrayOf(s[0] + v.nx, s[1] + v.ny, s[2] + v.nz) }
        if (g[0] * n[0] + g[1] * n[1] + g[2] * n[2] >= 0) indices += listOf(a, b, c) else indices += listOf(a, c, b)
    }

    // ---------------------------------------------------------------- UVs

    private fun applyUv(frame: MFrame, part: S3dPartSpec, where: String): MFrame {
        val uv: S3dUvSpec = part.uv ?: return frame
        val planar = when (uv.mode) {
            "unit" -> false
            "planar" -> true
            else -> throw InputError("$where: uv.mode must be unit or planar")
        }
        if (planar && uv.size <= 0) throw InputError("$where: uv.size must be > 0")
        val rect = uv.rect?.also { if (it.size != 4) throw InputError("$where: uv.rect must be [u0, v0, u1, v1]") }
        var vertices = frame.vertices
        if (planar) {
            // Per face, project on the plane its normal faces most: walls run u along the wall and v down.
            val out = ArrayList<MVertex>()
            val indices = ArrayList<Int>()
            for (t in 0 until frame.indices.size / 3) {
                val tri = frame.indices.subList(3 * t, 3 * t + 3).map { vertices[it] }
                val n = faceNormal(tri[0], tri[1], tri[2])
                for (v in tri) {
                    val (u, w) = if (abs(n[1]) >= sqrt(n[0] * n[0] + n[2] * n[2])) v.x to v.z else {
                        val r = normalize(n[2], 0.0, -n[0])               // y x n: right along the wall seen from outside
                        (v.x * r[0] + v.z * r[2]) to -v.y
                    }
                    indices += out.size
                    out += v.copy(u = u / uv.size, v = w / uv.size)
                }
            }
            return remapRect(MFrame(out, indices, frame.material), rect)
        }
        return remapRect(frame.copy(vertices = vertices), rect)
    }

    private fun remapRect(frame: MFrame, rect: List<Double>?): MFrame {
        if (rect == null) return frame
        val (u0, v0, u1, v1) = rect
        return frame.copy(vertices = frame.vertices.map { it.copy(u = u0 + it.u * (u1 - u0), v = v0 + it.v * (v1 - v0)) })
    }

    private fun resolve(path: String): Path = baseDirectory.resolve(path).toAbsolutePath().normalize()

    private fun vec(v: List<Double>, name: String): DoubleArray {
        if (v.size != 3 || v.any { !it.isFinite() }) throw InputError("$name must be [x, y, z] with finite numbers")
        return v.toDoubleArray()
    }

    companion object {
        private const val B0 = 0.30
        private const val PAD = 3
        private const val ATLAS_WIDTH = 64
        private const val ROW_HEIGHT = 4
        private val UNIT_QUAD = listOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 1.0), doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, 0.0))

        fun parseId(text: String, name: String): Long =
            text.trim().removePrefix("0x").removePrefix("0X").toLongOrNull(16)?.takeIf { it in 0..0xFFFF_FFFFL }
                ?: throw InputError("$name must be a 32-bit hexadecimal ID")

        fun parseColor(text: String, name: String): Int {
            val hex = text.trim().removePrefix("#")
            if (hex.length != 6) throw InputError("$name must be #RRGGBB")
            return hex.toIntOrNull(16) ?: throw InputError("$name must be #RRGGBB")
        }

        fun png(image: BufferedImage): ByteArray = ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }
}
