package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.S3dBounds
import com.github.caspervg.dbpfmcp.core.S3dVector
import io.github.memo33.scdbpf.S3d
import scala.Enumeration
import scala.jdk.javaapi.CollectionConverters
import io.github.memo33.scdbpf.S3d.`MatsBlend$` as ScMatsBlend
import io.github.memo33.scdbpf.S3d.`MatsFlags$` as ScMatsFlags
import io.github.memo33.scdbpf.S3d.`MatsFunc$` as ScMatsFunc
import io.github.memo33.scdbpf.S3d.`MagnifFilter$` as ScMagnifFilter
import io.github.memo33.scdbpf.S3d.`MinifFilter$` as ScMinifFilter
import io.github.memo33.scdbpf.S3d.`PlayMode$` as ScPlayMode
import io.github.memo33.scdbpf.S3d.`PrimType$` as ScPrimType
import io.github.memo33.scdbpf.S3d.`WrapMode$` as ScWrapMode

/** A vertex with an optional normal. The normal is used only to shade colour materials and is not stored in the S3D. */
internal data class MVertex(
    val x: Double, val y: Double, val z: Double,
    val u: Double, val v: Double,
    val nx: Double = 0.0, val ny: Double = 0.0, val nz: Double = 0.0,
)

/**
 * One animation frame of a mesh: a triangle list whose front side has (b - a) x (c - a) pointing outwards.
 * A frame without triangles is stored with block 0xFFFF, as Maxis does for meshes hidden in a frame.
 */
internal data class MFrame(val vertices: List<MVertex>, val indices: List<Int>, val material: S3d.MatsGroup?)

internal data class MMesh(val name: String?, val flags: Int, val frames: List<MFrame>)

/** An S3D with every mesh expanded to one triangle list per frame; S3D groups are shared again on encode. */
internal data class MModel(
    val meshes: List<MMesh>,
    val frameCount: Int,
    val frameRate: Int,
    val playMode: Int,
    val displacement: Float,
    val props: List<S3d.PropGroup> = emptyList(),
    val regp: List<S3d.RegpGroup> = emptyList(),
)

internal object S3dMeshModel {
    /** The scdbpf reader counts vertices and indices of a group as signed 16-bit numbers. */
    const val MAX_GROUP_SIZE = 32767

    // Animation play modes as cS3DModelInstanceAnimated reads them: 3 loops, 2 ping-pongs, others play once.
    const val PLAY_LOOP = 3
    const val PLAY_PINGPONG = 2
    const val PLAY_ONCE = 1

    /** Block index that means "none" in an ANIM frame record. */
    private const val NO_BLOCK = 0xFFFF

    fun fromS3d(s3d: S3d): MModel {
        val verts = CollectionConverters.asJava(s3d.vert())
        val indx = CollectionConverters.asJava(s3d.indx())
        val prim = CollectionConverters.asJava(s3d.prim())
        val mats = CollectionConverters.asJava(s3d.mats())
        val frameCount = s3d.anim().numFrames().toInt() and 0xFFFF
        val meshes = CollectionConverters.asJava(s3d.anim().groups()).mapIndexed { meshIndex, group ->
            fun blocks(values: scala.collection.immutable.IndexedSeq<Any>, size: Int, what: String): List<Int> =
                CollectionConverters.asJava(values).map { (it as Number).toInt() }.also { list ->
                    if (list.size != frameCount || list.any { it != NO_BLOCK && it !in 0 until size }) {
                        throw InputError("S3D mesh $meshIndex has an invalid $what block reference")
                    }
                }
            val vb = blocks(group.vertBlock(), verts.size, "vertex")
            val ib = blocks(group.indxBlock(), indx.size, "index")
            val pb = blocks(group.primBlock(), prim.size, "primitive")
            val mb = blocks(group.matsBlock(), mats.size, "material")
            val frames = (0 until frameCount).map { f ->
                val material = mats.getOrNull(mb[f])
                if (vb[f] == NO_BLOCK || ib[f] == NO_BLOCK || pb[f] == NO_BLOCK) return@map MFrame(emptyList(), emptyList(), material)
                val vertices = CollectionConverters.asJava(verts[vb[f]]).map {
                    MVertex(it.x().toDouble(), it.y().toDouble(), it.z().toDouble(), it.u().toDouble(), it.v().toDouble())
                }
                val indices = CollectionConverters.asJava(indx[ib[f]]).map { (it as Number).toInt() }
                val triangles = triangleList(indices, CollectionConverters.asJava(prim[pb[f]]), meshIndex)
                if (triangles.any { it !in vertices.indices }) {
                    throw InputError("S3D mesh $meshIndex has an out-of-range vertex index")
                }
                MFrame(vertices, triangles, material)
            }
            MMesh(group.name().let { if (it.isDefined) it.get() else null }, group.flags(), frames)
        }
        return MModel(
            meshes = meshes,
            frameCount = frameCount,
            frameRate = s3d.anim().frameRate().toInt(),
            playMode = s3d.anim().playMode().id(),
            displacement = s3d.anim().displacement(),
            props = CollectionConverters.asJava(s3d.prop()).toList(),
            regp = CollectionConverters.asJava(s3d.regp()).toList(),
        )
    }

    /** Expand strips, fans and quads into a plain triangle list. */
    private fun triangleList(indices: List<Int>, prims: List<S3d.Prim>, meshIndex: Int): List<Int> {
        val out = ArrayList<Int>()
        for (p in prims) {
            val first = p.firstIndx()
            val count = p.numIndxs()
            if (first < 0 || count < 0 || first.toLong() + count > indices.size) {
                throw InputError("S3D mesh $meshIndex has an out-of-range primitive")
            }
            val i = indices.subList(first, first + count)
            when (p.primType().id()) {
                0 -> for (k in 0 until count / 3 * 3) out += i[k]
                1 -> for (k in 0 until count - 2) {
                    if (k % 2 == 0) out += listOf(i[k], i[k + 1], i[k + 2]) else out += listOf(i[k + 1], i[k], i[k + 2])
                }
                2 -> for (k in 1 until count - 1) out += listOf(i[0], i[k], i[k + 1])
                6 -> for (k in 0 until count / 4) {
                    val q = i.subList(4 * k, 4 * k + 4)
                    out += listOf(q[0], q[1], q[2], q[0], q[2], q[3])
                }
                7 -> for (k in 0 until (count - 2) / 2) {
                    val (a, b, c, d) = listOf(i[2 * k], i[2 * k + 1], i[2 * k + 2], i[2 * k + 3])
                    out += listOf(a, b, d, a, d, c)
                }
                else -> throw InputError("S3D mesh $meshIndex uses unknown primitive type ${p.primType()}")
            }
        }
        return out
    }

    /** Encode with shared groups: equal vertex, index, primitive and material blocks are stored once. */
    fun toS3d(input: MModel): S3d {
        val model = splitLargeMeshes(input)
        if (model.meshes.isEmpty()) throw InputError("The model has no meshes")
        if (model.frameCount !in 1..0xFFFF) throw InputError("Frame count must be between 1 and 65535")
        val vert = LinkedHashMap<List<S3d.Vert>, Int>()
        val indx = LinkedHashMap<List<Int>, Int>()
        val prim = LinkedHashMap<Int, Int>()
        val mats = LinkedHashMap<S3d.MatsGroup, Int>()
        fun material(m: S3d.MatsGroup?) = if (m == null) NO_BLOCK else mats.getOrPut(m) { mats.size }
        val groups = model.meshes.mapIndexed { meshIndex, mesh ->
            if (mesh.frames.size != model.frameCount) {
                throw InputError("Mesh $meshIndex has ${mesh.frames.size} frames; the model has ${model.frameCount}")
            }
            val blocks = mesh.frames.map { frame ->
                val vs = frame.vertices.map {
                    S3d.Vert(it.x.toFloat(), it.y.toFloat(), it.z.toFloat(), it.u.toFloat(), it.v.toFloat())
                }
                if (vs.any { v -> !listOf(v.x(), v.y(), v.z(), v.u(), v.v()).all(Float::isFinite) }) {
                    throw InputError("Mesh $meshIndex has a vertex with a non-finite coordinate or UV")
                }
                if (frame.indices.isEmpty()) {
                    listOf(NO_BLOCK, NO_BLOCK, NO_BLOCK, material(frame.material))
                } else {
                    listOf(
                        vert.getOrPut(vs) { vert.size },
                        indx.getOrPut(frame.indices) { indx.size },
                        prim.getOrPut(frame.indices.size) { prim.size },
                        material(frame.material),
                    )
                }
            }
            if (listOf(vert, indx, prim, mats).any { it.size >= NO_BLOCK }) throw InputError("The model has more than 65534 groups")
            S3d.AnimGroup(
                seq(blocks.map { it[0] }), seq(blocks.map { it[1] }), seq(blocks.map { it[2] }), seq(blocks.map { it[3] }),
                scala.Option.apply(mesh.name), mesh.flags,
            )
        }
        val triangle = ScPrimType.`MODULE$`.apply(0)
        return S3d.apply(
            seq(vert.keys.map { S3d.VertGroup(seq(it)) }),
            seq(indx.keys.map { S3d.IndxGroup(seq(it)) }),
            seq(prim.keys.map { S3d.PrimGroup(seq(listOf(S3d.Prim(triangle, 0, it)))) }),
            seq(mats.keys.toList()),
            S3d.AnimSection(
                model.frameCount.toShort(), model.frameRate.toShort(), ScPlayMode.`MODULE$`.apply(model.playMode),
                model.displacement, seq(groups),
            ),
            seq(model.props),
            seq(model.regp),
        )
    }

    /** Split one-frame meshes that exceed the group size limits; props of a split mesh stay on its first part. */
    private fun splitLargeMeshes(model: MModel): MModel {
        fun tooLarge(f: MFrame) = f.vertices.size > MAX_GROUP_SIZE || f.indices.size > MAX_GROUP_SIZE
        if (model.meshes.none { m -> m.frames.any(::tooLarge) }) return model
        val newIndex = IntArray(model.meshes.size)
        val meshes = ArrayList<MMesh>()
        model.meshes.forEachIndexed { index, mesh ->
            newIndex[index] = meshes.size
            if (mesh.frames.none(::tooLarge)) {
                meshes += mesh
                return@forEachIndexed
            }
            if (mesh.frames.size != 1) {
                throw InputError("Animated mesh ${mesh.name ?: index} has more than $MAX_GROUP_SIZE vertices or indices in a frame")
            }
            val frame = mesh.frames[0]
            var remap = HashMap<Int, Int>()
            var vertices = ArrayList<MVertex>()
            var indices = ArrayList<Int>()
            var part = 0
            fun flush() {
                if (indices.isEmpty()) return
                meshes += MMesh(mesh.name?.let { "${it}_$part" }, mesh.flags, listOf(MFrame(vertices, indices, frame.material)))
                part++
                remap = HashMap(); vertices = ArrayList(); indices = ArrayList()
            }
            for (t in 0 until frame.indices.size / 3) {
                val corners = frame.indices.subList(3 * t, 3 * t + 3)
                if (indices.size + 3 > MAX_GROUP_SIZE || vertices.size + corners.count { it !in remap } > MAX_GROUP_SIZE) flush()
                for (c in corners) {
                    indices += remap.getOrPut(c) { vertices.add(frame.vertices[c]); vertices.size - 1 }
                }
            }
            flush()
        }
        val props = model.props.map { p ->
            val m = p.meshIndex().toInt()
            if (m in newIndex.indices) p.copy(newIndex[m].toShort(), p.frameIndex(), p.assignmentType(), p.assignedValue()) else p
        }
        return model.copy(meshes = meshes, props = props)
    }

    fun bounds(model: MModel, frame: Int? = null): S3dBounds? {
        var min = doubleArrayOf(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY)
        var max = doubleArrayOf(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY)
        var any = false
        for (mesh in model.meshes) {
            val frames = if (frame == null) mesh.frames else listOfNotNull(mesh.frames.getOrNull(frame))
            for (f in frames) for (i in f.indices) {
                val v = f.vertices[i]
                any = true
                min = doubleArrayOf(minOf(min[0], v.x), minOf(min[1], v.y), minOf(min[2], v.z))
                max = doubleArrayOf(maxOf(max[0], v.x), maxOf(max[1], v.y), maxOf(max[2], v.z))
            }
        }
        if (!any) return null
        return S3dBounds(
            S3dVector(min[0].toFloat(), min[1].toFloat(), min[2].toFloat()),
            S3dVector(max[0].toFloat(), max[1].toFloat(), max[2].toFloat()),
        )
    }

    fun texture(material: S3d.MatsGroup?): Long? =
        material?.let { CollectionConverters.asJava(it.materials()) }?.firstOrNull()?.let { it.id().toLong() and 0xFFFF_FFFFL }

    fun hasFlag(material: S3d.MatsGroup?, flag: Int): Boolean =
        material != null && (material.flags().toBitMask()[0] shr flag) and 1L == 1L

    // scdbpf enumeration values, by id.
    fun matsFunc(id: Int): Enumeration.Value = ScMatsFunc.`MODULE$`.apply(id)
    fun matsBlend(id: Int): Enumeration.Value = ScMatsBlend.`MODULE$`.apply(id)
    fun wrapMode(id: Int): Enumeration.Value = ScWrapMode.`MODULE$`.apply(id)
    fun magFilter(id: Int): Enumeration.Value = ScMagnifFilter.`MODULE$`.apply(id)
    fun minFilter(id: Int): Enumeration.Value = ScMinifFilter.`MODULE$`.apply(id)
    fun flags(mask: Long): Enumeration.ValueSet = ScMatsFlags.`MODULE$`.ValueSet().fromBitMask(longArrayOf(mask))

    fun <A> seq(values: List<A>): scala.collection.immutable.IndexedSeq<A> =
        CollectionConverters.asScala(values).toIndexedSeq()
}
