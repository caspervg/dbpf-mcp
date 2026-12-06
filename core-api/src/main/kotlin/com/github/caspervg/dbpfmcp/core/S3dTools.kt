@file:OptIn(ExperimentalSerializationApi::class)

package com.github.caspervg.dbpfmcp.core

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

// Specs of build_s3d, edit_s3d, render_s3d_png and export_s3d_obj. Vectors are [x, y, z] lists in metres:
// x east, y up, z south. IDs are hexadecimal strings.

/** Scale, then rotate (degrees about x, then y, then z, right-hand rule), then translate; scale and rotation act about [pivot]. */
@Serializable
data class S3dTransformSpec(
    /** One uniform factor or [x, y, z]. A negative factor mirrors; the face winding is corrected. */
    val scale: List<Double>? = null,
    val rotate: List<Double>? = null,
    val translate: List<Double>? = null,
    val pivot: List<Double>? = null,
)

/** UV layout of a generated part. */
@Serializable
data class S3dUvSpec(
    /** "unit": every face gets the whole texture. "planar": UVs from metres, one texture repeat per [size] metres. */
    val mode: String = "unit",
    val size: Double = 1.0,
    /** Sub-rectangle [u0, v0, u1, v1] of the texture (an atlas region). v = 0 is the top row of the image. */
    val rect: List<Double>? = null,
)

@Serializable
@JsonClassDiscriminator("kind")
sealed interface S3dPartSpec {
    val transform: S3dTransformSpec?
    val uv: S3dUvSpec?

    @Serializable
    @SerialName("box")
    data class Box(
        val min: List<Double>,
        val max: List<Double>,
        /** Faces to leave out: top, bottom, north (-z), south (+z), west (-x), east (+x). */
        val skip: List<String> = emptyList(),
        override val transform: S3dTransformSpec? = null,
        override val uv: S3dUvSpec? = null,
    ) : S3dPartSpec

    @Serializable
    @SerialName("cylinder")
    data class Cylinder(
        val radius: Double,
        val radiusTop: Double? = null,
        val from: List<Double> = listOf(0.0, 0.0, 0.0),
        val to: List<Double>,
        val segments: Int = 12,
        val caps: Boolean = true,
        /** Smooth normals on the side (for colour materials). */
        val smooth: Boolean = true,
        override val transform: S3dTransformSpec? = null,
        override val uv: S3dUvSpec? = null,
    ) : S3dPartSpec

    /** A vertical extrusion of a closed outline [[x, z], ...] (convex or concave, no holes). */
    @Serializable
    @SerialName("prism")
    data class Prism(
        val outline: List<List<Double>>,
        val bottom: Double = 0.0,
        val top: Double,
        val caps: Boolean = true,
        override val transform: S3dTransformSpec? = null,
        override val uv: S3dUvSpec? = null,
    ) : S3dPartSpec

    /** A flat four-corner face; the front side is where the corners run counter-clockwise. */
    @Serializable
    @SerialName("quad")
    data class Quad(
        val corners: List<List<Double>>,
        /** UV per corner; default (0,0), (1,0), (1,1), (0,1). */
        val uvs: List<List<Double>>? = null,
        val doubleSided: Boolean = false,
        override val transform: S3dTransformSpec? = null,
        override val uv: S3dUvSpec? = null,
    ) : S3dPartSpec

    /** Raw geometry: vertices [x, y, z, u, v] and a triangle list of vertex indices. */
    @Serializable
    @SerialName("triangles")
    data class Triangles(
        val vertices: List<List<Double>>,
        val indices: List<Int>,
        override val transform: S3dTransformSpec? = null,
        override val uv: S3dUvSpec? = null,
    ) : S3dPartSpec

    /** Faces of a Wavefront OBJ file, optionally only some objects/groups or one OBJ material. */
    @Serializable
    @SerialName("obj")
    data class Obj(
        val path: String,
        val objects: List<String>? = null,
        val objMaterial: String? = null,
        override val transform: S3dTransformSpec? = null,
        override val uv: S3dUvSpec? = null,
    ) : S3dPartSpec
}

@Serializable
data class S3dMaterialSpec(
    /** FSH instance of the texture. */
    val texture: String? = null,
    /** PNG file to encode as the FSH texture [texture] in the same package. */
    val png: String? = null,
    /** FSH format for [png]: Dxt1, Dxt3, A8R8G8B8 or A0R8G8B8. Default: Dxt1 (opaque), Dxt3 (cutout), A8R8G8B8 (blend). */
    val pngFormat: String? = null,
    /** "#RRGGBB": a plain colour, shaded by face direction through a generated brightness ramp. */
    val color: String? = null,
    /** "opaque", "cutout" (alpha test) or "blend" (alpha blending). */
    val alpha: String = "opaque",
    /** "repeat" or "clamp", for both axes. */
    val wrap: String = "repeat",
    /** "bilinear" or "nearest". */
    val filter: String = "bilinear",
    val backfaceCulling: Boolean = true,
    val name: String? = null,
)

@Serializable
data class S3dKeyframeSpec(
    val frame: Int,
    /** Interpolated linearly between keyframes (scale, rotate, translate per component). */
    val transform: S3dTransformSpec? = null,
    /** Added to all UVs from this keyframe on (held, not interpolated). */
    val uvOffset: List<Double>? = null,
    /** Material key from this keyframe on (held). */
    val material: String? = null,
)

@Serializable
data class S3dMeshSpec(
    val name: String? = null,
    val material: String,
    val parts: List<S3dPartSpec>,
    val transform: S3dTransformSpec? = null,
    val keyframes: List<S3dKeyframeSpec>? = null,
    /** Leave the mesh out of lower zooms (1 = all zooms). Only used with zoom variants. */
    val minZoom: Int = 1,
)

@Serializable
data class S3dAnimationSpec(
    val frames: Int,
    val frameRate: Int = 10,
    /** "loop", "pingpong" or "once". */
    val playMode: String = "loop",
)

/** One mesh per OBJ material, each using the [materials] entry of the same name. */
@Serializable
data class S3dObjImportSpec(
    val path: String,
    val transform: S3dTransformSpec? = null,
    val minZoom: Int = 1,
)

@Serializable
data class S3dModelSpec(
    val materials: Map<String, S3dMaterialSpec>,
    val meshes: List<S3dMeshSpec> = emptyList(),
    val obj: S3dObjImportSpec? = null,
    val animation: S3dAnimationSpec? = null,
)

/** Prop exemplar after Maxis' plain prop (Street4x1x2_Bench, SimCity_1.dat 0x2A8C0000). */
@Serializable
data class S3dPropExemplarSpec(
    val instance: String,
    val group: String = "C977C536",
    val name: String,
    /** Occupant Size [x, y, z]; default: the model bounds, at least 0.1 m. */
    val occupantSize: List<Double>? = null,
    val orientToSlope: Boolean = true,
    val previewable: Boolean = true,
    /** Building/prop Family IDs. */
    val families: List<String> = emptyList(),
    /** Zooms (1-5) in which the prop shows; Maxis' props use 2-5. */
    val appearanceZooms: List<Int> = listOf(2, 3, 4, 5),
)

/** Where models go: one entry, the five zooms (+0x100 per zoom), or the RKT1 set (+0x100 per zoom, +0x10 per rotation). */
enum class S3dVariants { SINGLE, ZOOMS, RKT1 }

data class S3dOutputOptions(
    val outputPath: String,
    val tgi: Tgi,
    val variants: S3dVariants = S3dVariants.SINGLE,
    val compressed: Boolean = true,
    val overwrite: Boolean = false,
    val merge: Boolean = false,
)

data class BuildS3dRequest(
    val output: S3dOutputOptions,
    val model: S3dModelSpec,
    /** Base directory for relative png/obj paths (the spec file's directory). */
    val baseDirectory: String? = null,
    /** FSH instance of the generated colour atlas; needed when a material has a colour. */
    val atlasTexture: Long? = null,
    /** FSH group of written textures; default the S3D group. */
    val textureGroup: Long? = null,
    val exemplar: S3dPropExemplarSpec? = null,
)

/** Meshes chosen by index, name or texture instance; a mesh matches if any list matches. Null selects all. */
@Serializable
data class S3dSelector(
    val meshes: List<Int>? = null,
    val names: List<String>? = null,
    val textures: List<String>? = null,
)

@Serializable
data class S3dMaterialPatch(
    val texture: String? = null,
    val alpha: String? = null,
    val wrap: String? = null,
    val filter: String? = null,
    val backfaceCulling: Boolean? = null,
)

@Serializable
@JsonClassDiscriminator("op")
sealed interface S3dEditOp {
    @Serializable
    @SerialName("transform")
    data class Transform(val transform: S3dTransformSpec, val select: S3dSelector? = null) : S3dEditOp

    /** Move the model so that the chosen point of its bounds is at 0 on each axis: "min", "center", "max" or "none". */
    @Serializable
    @SerialName("align")
    data class Align(
        val x: String = "none",
        val y: String = "none",
        val z: String = "none",
        val select: S3dSelector? = null,
    ) : S3dEditOp

    /** Flip, then quarter-turn about (0.5, 0.5), then scale, then offset the UVs. */
    @Serializable
    @SerialName("uv")
    data class Uv(
        val flipU: Boolean = false,
        val flipV: Boolean = false,
        val quarterTurns: Int = 0,
        val scale: List<Double>? = null,
        val offset: List<Double>? = null,
        val select: S3dSelector? = null,
    ) : S3dEditOp

    /** Cut the geometry at planes and keep the part with min <= axis <= max; cut faces get interpolated UVs. */
    @Serializable
    @SerialName("clip")
    data class Clip(
        val axis: String,
        val min: Double? = null,
        val max: Double? = null,
        val select: S3dSelector? = null,
    ) : S3dEditOp

    @Serializable
    @SerialName("removeMeshes")
    data class RemoveMeshes(val select: S3dSelector) : S3dEditOp

    @Serializable
    @SerialName("keepMeshes")
    data class KeepMeshes(val select: S3dSelector) : S3dEditOp

    @Serializable
    @SerialName("remapTextures")
    data class RemapTextures(val map: Map<String, String>) : S3dEditOp

    @Serializable
    @SerialName("material")
    data class Material(val set: S3dMaterialPatch, val select: S3dSelector? = null) : S3dEditOp

    /** Append the meshes of another S3D entry (path defaults to the source package). */
    @Serializable
    @SerialName("merge")
    data class Merge(
        val tgi: String,
        val path: String? = null,
        val transform: S3dTransformSpec? = null,
        /** "single": the same entry everywhere. "zooms" or "rkt1": tgi is a family base; each edited entry gets its own slot. */
        val variants: String = "single",
    ) : S3dEditOp

    @Serializable
    @SerialName("flipWinding")
    data class FlipWinding(val select: S3dSelector? = null) : S3dEditOp

    /** Add a back side to every face. */
    @Serializable
    @SerialName("doubleSided")
    data class DoubleSided(val select: S3dSelector? = null) : S3dEditOp
}

data class EditS3dRequest(
    val path: String,
    val tgi: Tgi,
    /**
     * SINGLE: edit one entry. ZOOMS: edit the five zoom entries, each on its own. RKT1: edit all 20 entries; each
     * rotation is turned back to rotation 0 for the ops, so BAT models keep the textures drawn for each view.
     */
    val sourceVariants: S3dVariants = S3dVariants.SINGLE,
    val ops: List<S3dEditOp>,
    val output: S3dOutputOptions,
)

@Serializable
data class S3dWrittenEntry(
    val tgi: Tgi,
    val kind: KnownEntryKind,
    val zoom: Int? = null,
    val rotation: Int? = null,
    val meshCount: Int = 0,
    val vertexCount: Int = 0,
    val triangleCount: Int = 0,
    val bounds: S3dBounds? = null,
)

@Serializable
data class WriteS3dResult(
    val outputPath: String,
    val entries: List<S3dWrittenEntry>,
    val packageEntryCount: Int,
    val bytesWritten: Long,
    val warnings: List<String>,
)

/** One model in a rendered scene. */
data class S3dSceneModel(
    val path: String,
    val tgi: Tgi,
    /** RKT1: [tgi] is the family base; the entry for the view's zoom and rotation is drawn. */
    val variants: S3dVariants = S3dVariants.SINGLE,
    val offset: List<Double> = listOf(0.0, 0.0, 0.0),
    /** Quarter turns of the model in the scene (as the RKT1 rotation slots: +x to +z). */
    val rotation: Int = 0,
)

data class RenderS3dRequest(
    val models: List<S3dSceneModel>,
    val outputPath: String,
    /** Game zoom 1-5 and view rotation 0-3. */
    val zoom: Int = 5,
    val rotation: Int = 0,
    /** Free camera (degrees) instead of the game camera. */
    val yaw: Double? = null,
    val pitch: Double? = null,
    /** "textured", "shaded" or "wireframe". */
    val mode: String = "textured",
    /** Night: dimmed light, then the night textures (instance + 0x8000) over it at full brightness, as the game does. */
    val night: Boolean = false,
    val edges: Boolean = false,
    /** Fit the picture into size x size pixels; default the game's pixel scale for the zoom. */
    val size: Int? = null,
    /** "#RRGGBB"; default transparent. */
    val background: String? = null,
    /** "none", "rotations" (1 x 4), "zooms" (1 x 5) or "all" (5 rows of zooms x 4 rotations). */
    val sheet: String = "none",
    val frame: Int = 0,
    val supersample: Int = 2,
    /** Packages and folders searched for FSH textures after each model's own package; folders in game load order. */
    val texturePaths: List<String> = emptyList(),
)

@Serializable
data class RenderS3dResult(
    val outputPath: String,
    val width: Int,
    val height: Int,
    val tiles: Int,
    val trianglesDrawn: Int,
    val pixelsPerMetre: Double,
    val texturesFound: List<String>,
    val texturesMissing: List<String>,
    val warnings: List<String>,
)

data class ExportS3dObjRequest(
    val path: String,
    val tgi: Tgi,
    val outputPath: String,
    val frame: Int = 0,
    val texturePaths: List<String> = emptyList(),
)

@Serializable
data class ExportS3dObjResult(
    val objPath: String,
    val mtlPath: String,
    val texturePngs: List<String>,
    val meshCount: Int,
    val vertexCount: Int,
    val triangleCount: Int,
    val texturesMissing: List<String>,
    val warnings: List<String>,
)
