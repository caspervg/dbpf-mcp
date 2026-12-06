package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.S3dEditOp
import com.github.caspervg.dbpfmcp.core.S3dMaterialPatch
import com.github.caspervg.dbpfmcp.core.S3dSelector
import io.github.memo33.scdbpf.S3d
import scala.jdk.javaapi.CollectionConverters

/**
 * Applies edit_s3d operations in order. [load] reads another S3D for "merge" (path null: the source package;
 * variants as in the merge op). One editor can edit several entries of a family; call [finish] after the last.
 */
internal class S3dEditor(
    private val load: (path: String?, tgi: String, variants: String) -> MModel,
    private val warnings: MutableList<String>,
) {
    /** Per remapTextures op: the keys no edited entry has used yet. */
    private val unusedRemapKeys = HashMap<Int, MutableSet<Long>>()

    fun apply(source: MModel, ops: List<S3dEditOp>): MModel = ops.foldIndexed(source) { index, model, op ->
        try {
            applyOne(index, model, op)
        } catch (error: InputError) {
            throw InputError("ops[$index] (${opName(op)}): ${error.message}")
        }
    }

    fun finish() {
        unusedRemapKeys.toSortedMap().forEach { (index, keys) ->
            keys.sorted().forEach { warnings += "ops[$index] (remapTextures): no material uses texture %08X".format(it) }
        }
    }

    private fun applyOne(index: Int, model: MModel, op: S3dEditOp): MModel = when (op) {
        is S3dEditOp.Transform -> {
            val affine = Affine.of(op.transform)
            mapFrames(model, op.select) { S3dGeometry.transform(it, affine) }
                .let { if (op.select == null) it.copy(regp = transformRegp(it.regp, affine)) else it }
        }
        is S3dEditOp.Align -> {
            val selected = model.copy(meshes = model.meshes.filterIndexed { i, m -> matches(op.select, i, m) })
            val b = S3dMeshModel.bounds(selected) ?: throw InputError("The selected meshes have no geometry")
            fun offset(mode: String, lo: Float, hi: Float, axis: String): Double = when (mode) {
                "none" -> 0.0
                "min" -> -lo.toDouble()
                "max" -> -hi.toDouble()
                "center" -> -(lo + hi) / 2.0
                else -> throw InputError("align.$axis must be min, center, max or none")
            }
            val affine = Affine.translation(
                offset(op.x, b.min.x, b.max.x, "x"), offset(op.y, b.min.y, b.max.y, "y"), offset(op.z, b.min.z, b.max.z, "z"),
            )
            mapFrames(model, op.select) { S3dGeometry.transform(it, affine) }
                .let { if (op.select == null) it.copy(regp = transformRegp(it.regp, affine)) else it }
        }
        is S3dEditOp.Uv -> {
            val turns = Math.floorMod(op.quarterTurns, 4)
            val scale = op.scale?.also { if (it.size != 2) throw InputError("scale must be [u, v]") } ?: listOf(1.0, 1.0)
            val offset = op.offset?.also { if (it.size != 2) throw InputError("offset must be [u, v]") } ?: listOf(0.0, 0.0)
            mapFrames(model, op.select) { frame ->
                frame.copy(vertices = frame.vertices.map { v ->
                    var u = if (op.flipU) 1 - v.u else v.u
                    var w = if (op.flipV) 1 - v.v else v.v
                    repeat(turns) { val t = u; u = w; w = 1 - t }          // (u, v) -> (v, 1 - u) about (0.5, 0.5)
                    v.copy(u = u * scale[0] + offset[0], v = w * scale[1] + offset[1])
                })
            }
        }
        is S3dEditOp.Clip -> {
            val axis = when (op.axis) { "x" -> 0; "y" -> 1; "z" -> 2; else -> throw InputError("axis must be x, y or z") }
            if (op.min == null && op.max == null) throw InputError("give min, max or both")
            if (op.min != null && op.max != null && op.min!! > op.max!!) throw InputError("min must not be above max")
            mapFrames(model, op.select) { S3dGeometry.clip(it, axis, op.min, op.max) }
        }
        is S3dEditOp.RemoveMeshes -> keepMeshes(model) { i, m -> !matches(op.select, i, m) }
        is S3dEditOp.KeepMeshes -> keepMeshes(model) { i, m -> matches(op.select, i, m) }
        is S3dEditOp.RemapTextures -> {
            val map = op.map.entries.associate { (k, v) -> S3dBuilder.parseId(k, "map key") to S3dBuilder.parseId(v, "map value") }
            val unused = unusedRemapKeys.getOrPut(index) { map.keys.toMutableSet() }
            mapFrames(model, null) { frame ->
                val id = S3dMeshModel.texture(frame.material)
                val target = id?.let(map::get) ?: return@mapFrames frame
                unused -= id
                frame.copy(material = patch(frame.material!!, S3dMaterialPatch(texture = "%08X".format(target))))
            }
        }
        is S3dEditOp.Material -> mapFrames(model, op.select) { frame ->
            val material = frame.material ?: return@mapFrames frame
            frame.copy(material = patch(material, op.set))
        }
        is S3dEditOp.Merge -> merge(model, load(op.path, op.tgi, op.variants), op)
        is S3dEditOp.FlipWinding -> mapFrames(model, op.select) { it.copy(indices = S3dGeometry.flipWinding(it.indices)) }
        is S3dEditOp.DoubleSided -> mapFrames(model, op.select) { it.copy(indices = it.indices + S3dGeometry.flipWinding(it.indices)) }
    }

    private fun merge(model: MModel, other: MModel, op: S3dEditOp.Merge): MModel {
        val affine = Affine.of(op.transform)
        if (model.frameCount != other.frameCount && model.frameCount != 1 && other.frameCount != 1) {
            throw InputError("the models have ${model.frameCount} and ${other.frameCount} frames; only a static model can join an animated one")
        }
        val count = maxOf(model.frameCount, other.frameCount)
        fun frames(m: MModel): List<MMesh> = m.meshes.map { mesh ->
            if (m.frameCount == count) mesh else mesh.copy(frames = List(count) { mesh.frames[0] })
        }
        val added = frames(other).map { mesh -> mesh.copy(frames = mesh.frames.map { S3dGeometry.transform(it, affine) }) }
        val props = other.props.map {
            it.copy((it.meshIndex() + model.meshes.size).toShort(), it.frameIndex(), it.assignmentType(), it.assignedValue())
        }
        if (other.regp.isNotEmpty()) warnings += "merge: the registration points of ${op.tgi} were not added"
        val base = if (model.frameCount == count) model else model.copy(frameRate = other.frameRate, playMode = other.playMode)
        return base.copy(meshes = frames(model) + added, frameCount = count, props = model.props + props)
    }

    private fun keepMeshes(model: MModel, keep: (Int, MMesh) -> Boolean): MModel {
        val newIndex = HashMap<Int, Int>()
        val meshes = model.meshes.filterIndexed { i, m -> keep(i, m).also { if (it) newIndex[i] = newIndex.size } }
        if (meshes.isEmpty()) throw InputError("no mesh would be left")
        val props = model.props.mapNotNull { p ->
            newIndex[p.meshIndex().toInt()]?.let { p.copy(it.toShort(), p.frameIndex(), p.assignmentType(), p.assignedValue()) }
        }
        return model.copy(meshes = meshes, props = props)
    }

    private fun mapFrames(model: MModel, select: S3dSelector?, f: (MFrame) -> MFrame): MModel {
        var any = false
        val meshes = model.meshes.mapIndexed { i, mesh ->
            if (!matches(select, i, mesh)) mesh else {
                any = true
                mesh.copy(frames = mesh.frames.map { if (it.indices.isEmpty()) it else f(it) })
            }
        }
        if (!any) throw InputError("select matches no mesh")
        return model.copy(meshes = meshes)
    }

    private fun matches(select: S3dSelector?, index: Int, mesh: MMesh): Boolean {
        if (select == null) return true
        val textures = select.textures?.map { S3dBuilder.parseId(it, "select.textures") }
        return (select.meshes?.contains(index) == true) ||
            (select.names?.contains(mesh.name) == true) ||
            (textures != null && mesh.frames.any { S3dMeshModel.texture(it.material) in textures })
    }

    private fun patch(material: S3d.MatsGroup, set: S3dMaterialPatch): S3d.MatsGroup {
        var flags = material.flags().toBitMask()[0]
        var source = material.sourceBlend()
        var destination = material.destBlend()
        var threshold = material.alphaThreshold()
        fun flag(id: Int, on: Boolean) { flags = if (on) flags or (1L shl id) else flags and (1L shl id).inv() }
        set.alpha?.let {
            when (it) {
                "opaque" -> { flag(0, false); flag(4, false); flag(7, true); source = S3dMeshModel.matsBlend(1); destination = S3dMeshModel.matsBlend(0) }
                "cutout" -> { flag(0, true); flag(4, false); flag(7, true); threshold = 0x7FFF; source = S3dMeshModel.matsBlend(1); destination = S3dMeshModel.matsBlend(0) }
                "blend" -> { flag(0, true); flag(4, true); flag(7, false); threshold = 0; source = S3dMeshModel.matsBlend(4); destination = S3dMeshModel.matsBlend(5) }
                else -> throw InputError("set.alpha must be opaque, cutout or blend")
            }
        }
        set.backfaceCulling?.let { flag(3, it) }
        val wrap = set.wrap?.let { when (it) { "repeat" -> 3; "clamp" -> 2; else -> throw InputError("set.wrap must be repeat or clamp") } }
        val filter = set.filter?.let { when (it) { "bilinear" -> 1; "nearest" -> 0; else -> throw InputError("set.filter must be bilinear or nearest") } }
        val texture = set.texture?.let { S3dBuilder.parseId(it, "set.texture").toInt() }
        val materials = CollectionConverters.asJava(material.materials()).map { m ->
            m.copy(
                texture ?: m.id(),
                wrap?.let(S3dMeshModel::wrapMode) ?: m.wrapU(),
                wrap?.let(S3dMeshModel::wrapMode) ?: m.wrapV(),
                filter?.let(S3dMeshModel::magFilter) ?: m.magFilter(),
                filter?.let(S3dMeshModel::minFilter) ?: m.minFilter(),
                m.animRate(), m.animMode(), m.name(),
            )
        }
        return material.copy(
            S3dMeshModel.flags(flags), material.alphaFunc(), material.depthFunc(), source, destination, threshold,
            material.matClass(), material.reserved(), S3dMeshModel.seq(materials),
        )
    }

    /** Registration points move with the model; their orientations are kept. */
    private fun transformRegp(regp: List<S3d.RegpGroup>, affine: Affine): List<S3d.RegpGroup> {
        if (regp.isEmpty()) return regp
        warnings += "Registration point positions were transformed; their orientations were not changed"
        return regp.map { g ->
            val ts = CollectionConverters.asJava(g.translations()).map { t ->
                val p = affine.point(t.x().toDouble(), t.y().toDouble(), t.z().toDouble())
                S3d.Translation(p[0].toFloat(), p[1].toFloat(), p[2].toFloat())
            }
            g.copy(g.name(), S3dMeshModel.seq(ts), g.orientations())
        }
    }

    private fun opName(op: S3dEditOp) = op::class.simpleName?.replaceFirstChar { it.lowercase() } ?: "op"
}

/**
 * The model turned [quarterTurns] quarter turns, (x, z) -> (-z, x) per turn: the step between the rotations of an
 * RKT1 family. Registration point positions turn too; their orientations do not.
 */
internal fun turnModel(model: MModel, quarterTurns: Int): MModel {
    if (Math.floorMod(quarterTurns, 4) == 0) return model
    val affine = Affine.quarterTurns(quarterTurns)
    return model.copy(
        meshes = model.meshes.map { mesh -> mesh.copy(frames = mesh.frames.map { S3dGeometry.transform(it, affine) }) },
        regp = model.regp.map { g ->
            val ts = CollectionConverters.asJava(g.translations()).map { t ->
                val p = affine.point(t.x().toDouble(), t.y().toDouble(), t.z().toDouble())
                S3d.Translation(p[0].toFloat(), p[1].toFloat(), p[2].toFloat())
            }
            g.copy(g.name(), S3dMeshModel.seq(ts), g.orientations())
        },
    )
}
