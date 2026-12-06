package com.github.caspervg.dbpfmcp.integration

import com.github.caspervg.dbpfmcp.backend.scdbpf.ScdbpfAdapter
import com.github.caspervg.dbpfmcp.core.BuildS3dRequest
import com.github.caspervg.dbpfmcp.core.EditS3dRequest
import com.github.caspervg.dbpfmcp.core.ExportS3dObjRequest
import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.KnownEntryKind
import com.github.caspervg.dbpfmcp.core.ReadExemplarRequest
import com.github.caspervg.dbpfmcp.core.ReadFshRequest
import com.github.caspervg.dbpfmcp.core.ReadS3dRequest
import com.github.caspervg.dbpfmcp.core.RenderS3dRequest
import com.github.caspervg.dbpfmcp.core.S3dAnimationSpec
import com.github.caspervg.dbpfmcp.core.S3dEditOp
import com.github.caspervg.dbpfmcp.core.S3dKeyframeSpec
import com.github.caspervg.dbpfmcp.core.S3dMaterialSpec
import com.github.caspervg.dbpfmcp.core.S3dMeshSpec
import com.github.caspervg.dbpfmcp.core.S3dModelSpec
import com.github.caspervg.dbpfmcp.core.S3dObjImportSpec
import com.github.caspervg.dbpfmcp.core.S3dOutputOptions
import com.github.caspervg.dbpfmcp.core.S3dPartSpec
import com.github.caspervg.dbpfmcp.core.S3dPropExemplarSpec
import com.github.caspervg.dbpfmcp.core.S3dSceneModel
import com.github.caspervg.dbpfmcp.core.S3dSelector
import com.github.caspervg.dbpfmcp.core.S3dTransformSpec
import com.github.caspervg.dbpfmcp.core.S3dVariants
import com.github.caspervg.dbpfmcp.core.Tgi
import io.github.memo33.scdbpf.BufferedEntry
import io.github.memo33.scdbpf.DbpfFile
import io.github.memo33.scdbpf.DbpfType
import io.github.memo33.scdbpf.S3d
import io.github.memo33.scdbpf.StreamedEntry
import org.junit.jupiter.api.io.TempDir
import scala.jdk.javaapi.CollectionConverters
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class S3dToolsIntegrationTest {
    @TempDir
    lateinit var tempDir: Path

    private val adapter = ScdbpfAdapter()
    private val base = Tgi(0x5AD0E817L, 0x1ABE787DL, 0x7A000000L)
    private val handler = io.github.memo33.scdbpf.`package`.strategy().throwExceptions()

    private fun output(name: String, variants: S3dVariants = S3dVariants.SINGLE, tgi: Tgi = base) =
        S3dOutputOptions(outputPath = tempDir.resolve(name).toString(), tgi = tgi, variants = variants)

    private fun png(name: String, argb: Int): String {
        val image = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until 16) for (x in 0 until 16) image.setRGB(x, y, argb)
        val file = tempDir.resolve(name)
        ImageIO.write(image, "png", file.toFile())
        return file.toString()
    }

    /** A post with a sign: a colour box and cylinder, a textured double-sided quad, and a prism base. */
    private fun propModel(animated: Boolean = false) = S3dModelSpec(
        materials = mapOf(
            "grey" to S3dMaterialSpec(color = "#808080"),
            "sign" to S3dMaterialSpec(texture = "7A0000F0", png = png("sign.png", 0xFFFF0000.toInt()), alpha = "cutout"),
        ),
        meshes = listOf(
            S3dMeshSpec(
                name = "Post", material = "grey",
                parts = listOf(
                    S3dPartSpec.Box(min = listOf(-0.1, 0.0, -0.1), max = listOf(0.1, 3.0, 0.1), skip = listOf("bottom")),
                    S3dPartSpec.Cylinder(radius = 0.15, from = listOf(0.0, 3.0, 0.0), to = listOf(0.0, 3.2, 0.0), segments = 8),
                    S3dPartSpec.Prism(outline = listOf(listOf(-0.4, -0.4), listOf(0.4, -0.4), listOf(0.4, 0.4), listOf(0.0, 0.1), listOf(-0.4, 0.4)), top = 0.1),
                ),
                transform = S3dTransformSpec(translate = listOf(2.0, 0.0, 0.0)),
            ),
            S3dMeshSpec(
                name = "Sign", material = "sign",
                parts = listOf(S3dPartSpec.Quad(
                    corners = listOf(listOf(-0.5, 3.0, 0.15), listOf(0.5, 3.0, 0.15), listOf(0.5, 2.0, 0.15), listOf(-0.5, 2.0, 0.15)).reversed(),
                    doubleSided = true,
                )),
                transform = S3dTransformSpec(translate = listOf(2.0, 0.0, 0.0)),
                keyframes = if (animated) listOf(
                    S3dKeyframeSpec(0, S3dTransformSpec(rotate = listOf(0.0, 0.0, 0.0), pivot = listOf(2.0, 0.0, 0.0))),
                    S3dKeyframeSpec(9, S3dTransformSpec(rotate = listOf(0.0, 90.0, 0.0), pivot = listOf(2.0, 0.0, 0.0))),
                ) else null,
                minZoom = 3,
            ),
        ),
        animation = if (animated) S3dAnimationSpec(frames = 10, playMode = "pingpong") else null,
    )

    @Suppress("UNCHECKED_CAST")
    private fun s3d(path: String, tgi: Tgi): S3d {
        val dbpf = DbpfFile.read(Path.of(path).toFile(), handler) as io.github.memo33.scdbpf.DbpfFile
        val entry = CollectionConverters.asJava(dbpf.entries()).map { it as StreamedEntry }.first {
            val t = it.tgi()
            (t.iid() as Number).toLong() and 0xFFFFFFFFL == tgi.instance && (t.gid() as Number).toLong() and 0xFFFFFFFFL == tgi.group
        }
        return ((entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>).convert(handler, S3d.contentConverter()) as BufferedEntry<S3d>).content()
    }

    /** Every triangle of the frame-0 meshes as three [x, y, z] corners. */
    private fun triangles(model: S3d): List<List<DoubleArray>> {
        val verts = CollectionConverters.asJava(model.vert())
        val indx = CollectionConverters.asJava(model.indx())
        return CollectionConverters.asJava(model.anim().groups()).flatMap { g ->
            val vb = (CollectionConverters.asJava(g.vertBlock())[0] as Number).toInt()
            val ib = (CollectionConverters.asJava(g.indxBlock())[0] as Number).toInt()
            if (vb == 0xFFFF) return@flatMap emptyList()
            val v = CollectionConverters.asJava(verts[vb])
            CollectionConverters.asJava(indx[ib]).map { (it as Number).toInt() }.chunked(3).map { tri ->
                tri.map { doubleArrayOf(v[it].x().toDouble(), v[it].y().toDouble(), v[it].z().toDouble()) }
            }
        }
    }

    private fun normal(t: List<DoubleArray>): DoubleArray {
        val u = DoubleArray(3) { t[1][it] - t[0][it] }
        val v = DoubleArray(3) { t[2][it] - t[0][it] }
        return doubleArrayOf(u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
    }

    @Test
    fun `a built model family reads back with read_s3d, with its textures and prop exemplar`() {
        val out = output("prop.dat", S3dVariants.RKT1)
        val result = adapter.buildS3d(BuildS3dRequest(
            output = out, model = propModel(), atlasTexture = 0x7A0000F1L,
            exemplar = S3dPropExemplarSpec(instance = "7A0000AA", name = "Test post"),
        ))

        val s3dEntries = result.entries.filter { it.kind == KnownEntryKind.S3D }
        assertEquals(20, s3dEntries.size)
        assertEquals(23, result.packageEntryCount)            // 20 models, sign texture, colour atlas, exemplar
        for (zoom in 1..5) for (rotation in 0..3) {
            val tgi = base.copy(instance = base.instance + (zoom - 1) * 0x100L + rotation * 0x10L)
            val model = adapter.readS3d(ReadS3dRequest(out.outputPath, tgi))
            // The sign only shows from zoom 3 on.
            assertEquals(if (zoom >= 3) 2 else 1, model.animGroups.size, "zoom $zoom rotation $rotation")
            assertEquals(1, model.animFrameCount)
        }
        // Rotation 1 is rotation 0 turned a quarter: (x, z) -> (-z, x), so the post moves from x = 2 to z = 2.
        val r0 = s3dEntries.first { it.zoom == 5 && it.rotation == 0 }.bounds!!
        val r1 = s3dEntries.first { it.zoom == 5 && it.rotation == 1 }.bounds!!
        assertEquals(r0.min.x, r1.min.z, 1e-4f)
        assertEquals(-r0.max.z, r1.min.x, 1e-4f)

        val atlas = adapter.readFsh(ReadFshRequest(out.outputPath, Tgi(0x7AB50E44L, base.group, 0x7A0000F1L)))
        assertEquals(64, atlas.elements.single().images.first().width)
        adapter.readFsh(ReadFshRequest(out.outputPath, Tgi(0x7AB50E44L, base.group, 0x7A0000F0L)))

        val exemplar = adapter.readExemplar(ReadExemplarRequest(out.outputPath, Tgi(0x6534284AL, 0xC977C536L, 0x7A0000AAL)))
        val rkt1 = exemplar.properties.single { it.id == 0x27812821L }
        assertEquals(listOf(0x5AD0E817L, base.group, base.instance), rkt1.values.map { it.toString().removeSurrounding("\"").let { v -> if (v.startsWith("0x")) v.drop(2).toLong(16) else v.toLong() } })
        val size = exemplar.properties.single { it.id == 0x27812810L }.values.map { it.toString().toDouble() }
        assertEquals(1.0, size[0], 1e-4)          // the sign is the widest part
        assertEquals(3.2, size[1], 1e-4)
    }

    @Test
    fun `generated faces point outwards and mirroring keeps them so`() {
        val out = output("box.dat")
        adapter.buildS3d(BuildS3dRequest(out, S3dModelSpec(
            materials = mapOf("m" to S3dMaterialSpec(texture = "00000001")),
            meshes = listOf(
                S3dMeshSpec(material = "m", parts = listOf(
                    S3dPartSpec.Box(min = listOf(1.0, 0.0, 1.0), max = listOf(3.0, 2.0, 2.0)),
                    S3dPartSpec.Cylinder(radius = 0.5, radiusTop = 0.2, from = listOf(5.0, 0.0, 0.0), to = listOf(5.0, 1.0, 1.0)),
                )),
            ),
        )))
        fun assertOutwards(path: String, tgi: Tgi) {
            val tris = triangles(s3d(path, tgi))
            assertTrue(tris.isNotEmpty())
            for (t in tris) {
                val n = normal(t)
                val centre = DoubleArray(3) { k -> t.sumOf { it[k] } / 3 }
                // Box centre at (2, 1, 1.5) or (-2, 1, 1.5) after mirroring; cylinder axis near x = +-5.
                val inside = if (abs(abs(centre[0]) - 5) < 1) doubleArrayOf(5.0 * Math.signum(centre[0]), 0.5, 0.5) else doubleArrayOf(2.0 * Math.signum(centre[0]), 1.0, 1.5)
                val out = DoubleArray(3) { centre[it] - inside[it] }
                assertTrue(n[0] * out[0] + n[1] * out[1] + n[2] * out[2] > 0, "inward face at ${centre.toList()}")
            }
        }
        assertOutwards(out.outputPath, base)
        val mirrored = output("mirrored.dat")
        adapter.editS3d(EditS3dRequest(out.outputPath, base, ops = listOf(S3dEditOp.Transform(S3dTransformSpec(scale = listOf(-1.0, 1.0, 1.0)))), output = mirrored))
        assertOutwards(mirrored.outputPath, base)
    }

    @Test
    fun `edit ops clip, remove, remap, merge and write a zoom family`() {
        val source = output("source.dat")
        adapter.buildS3d(BuildS3dRequest(source, propModel(animated = true), atlasTexture = 0x7A0000F1L))
        val other = output("other.dat", tgi = base.copy(instance = 0x7B000000L))
        adapter.buildS3d(BuildS3dRequest(other, S3dModelSpec(
            materials = mapOf("m" to S3dMaterialSpec(texture = "00000002")),
            meshes = listOf(S3dMeshSpec(name = "Block", material = "m", parts = listOf(S3dPartSpec.Box(listOf(-1.0, 0.0, -1.0), listOf(1.0, 1.0, 1.0))))),
        )))

        val edited = output("edited.dat", S3dVariants.ZOOMS)
        val result = adapter.editS3d(EditS3dRequest(
            path = source.outputPath, tgi = base,
            ops = listOf(
                S3dEditOp.Clip(axis = "y", max = 2.5),
                S3dEditOp.RemapTextures(mapOf("7A0000F0" to "7A0000F7")),
                S3dEditOp.Merge(tgi = "5AD0E817-1ABE787D-7B000000", path = other.outputPath, transform = S3dTransformSpec(translate = listOf(-4.0, 0.0, 0.0))),
                S3dEditOp.RemoveMeshes(S3dSelector(names = listOf("Post"))),
                S3dEditOp.Align(y = "min"),
            ),
            output = edited,
        ))
        assertEquals(5, result.entries.size)
        val zoom5 = adapter.readS3d(ReadS3dRequest(edited.outputPath, base.copy(instance = base.instance + 0x400)))
        assertEquals(listOf("Sign", "Block"), zoom5.animGroups.map { it.name })
        assertEquals(10, zoom5.animFrameCount)                   // the static block was repeated for each frame
        assertTrue(zoom5.matsGroups.flatMap { it.materials }.any { it.id == "7A0000F7" })
        val bounds = result.entries.last().bounds!!
        assertEquals(0f, bounds.min.y, 1e-4f)
        assertTrue(bounds.max.y <= 2.5f + 1e-4f)                // the sign was cut at 2.5 m (before align, min y was 0)

        val error = assertFailsWith<InputError> {
            adapter.editS3d(EditS3dRequest(source.outputPath, base, ops = listOf(S3dEditOp.KeepMeshes(S3dSelector(names = listOf("Nothing")))), output = output("x.dat")))
        }
        assertTrue(error.message!!.startsWith("ops[0] (keepMeshes)"))
    }

    @Test
    fun `renders textured, shaded and sheet pictures with the game camera`() {
        val out = output("render.dat", S3dVariants.RKT1)
        adapter.buildS3d(BuildS3dRequest(out, propModel(), atlasTexture = 0x7A0000F1L))
        val picture = tempDir.resolve("render.png")
        val result = adapter.renderS3dPng(RenderS3dRequest(
            models = listOf(S3dSceneModel(out.outputPath, base, S3dVariants.RKT1)), outputPath = picture.toString(),
        ))
        assertEquals(listOf("1ABE787D"), result.texturesFound.map { it.split('-')[1] }.distinct())
        assertTrue(result.texturesMissing.isEmpty(), result.warnings.toString())
        assertEquals(7.0, result.pixelsPerMetre)
        val image = ImageIO.read(picture.toFile())
        assertEquals(0, image.getRGB(0, 0) ushr 24)               // transparent background
        val pixels = (0 until image.height).flatMap { y -> (0 until image.width).map { x -> image.getRGB(x, y) } }
        assertTrue(pixels.any { it ushr 24 == 255 && (it shr 16 and 0xFF) > 200 && (it shr 8 and 0xFF) < 40 }, "the red sign is drawn")
        assertTrue(pixels.any { it ushr 24 == 255 && abs((it shr 16 and 0xFF) - (it and 0xFF)) < 4 && (it and 0xFF) in 30..140 }, "the grey post is drawn")

        val sheet = adapter.renderS3dPng(RenderS3dRequest(
            models = listOf(S3dSceneModel(out.outputPath, base, S3dVariants.RKT1)), outputPath = tempDir.resolve("sheet.png").toString(),
            sheet = "all", size = 64, mode = "shaded", edges = true, background = "#336633",
        ))
        assertEquals(20, sheet.tiles)
        assertEquals(4 * 64, sheet.width)
        assertEquals(5 * 64, sheet.height)
        val wire = adapter.renderS3dPng(RenderS3dRequest(
            models = listOf(S3dSceneModel(out.outputPath, base)), outputPath = tempDir.resolve("wire.png").toString(),
            mode = "wireframe", yaw = 90.0, pitch = 30.0,
        ))
        assertTrue(wire.trianglesDrawn == 0 && wire.width > 0)
    }

    @Test
    fun `an exported OBJ builds back into the same model`() {
        val out = output("obj-source.dat")
        adapter.buildS3d(BuildS3dRequest(out, propModel(), atlasTexture = 0x7A0000F1L))
        val obj = adapter.exportS3dObj(ExportS3dObjRequest(out.outputPath, base, tempDir.resolve("export/post.obj").toString()))
        assertEquals(2, obj.meshCount)
        assertEquals(2, obj.texturePngs.size)
        assertTrue(Files.readString(Path.of(obj.mtlPath)).contains("map_Kd tex_7A0000F0.png"))

        val back = adapter.buildS3d(BuildS3dRequest(
            output("obj-back.dat"), S3dModelSpec(materials = emptyMap(), obj = S3dObjImportSpec(path = obj.objPath)),
        ))
        val before = adapter.readS3d(ReadS3dRequest(out.outputPath, base))
        val after = back.entries.single()
        assertEquals(before.totalIndices / 3, after.triangleCount)
        val original = adapter.buildS3d(BuildS3dRequest(output("again.dat"), propModel(), atlasTexture = 0x7A0000F1L)).entries.first { it.kind == KnownEntryKind.S3D }
        val (b0, b1) = original.bounds!! to after.bounds!!
        listOf(b0.min.x to b1.min.x, b0.min.y to b1.min.y, b0.min.z to b1.min.z, b0.max.x to b1.max.x, b0.max.y to b1.max.y, b0.max.z to b1.max.z)
            .forEach { (x, y) -> assertEquals(x, y, 1e-4f) }
        assertTrue(adapter.readS3d(ReadS3dRequest(back.outputPath, base)).matsGroups.flatMap { it.materials }.map { it.id }.containsAll(listOf("7A0000F0", "7A0000F1")))
    }

    @Test
    fun `a texture with the right instance in another group is not used`() {
        val tgi = base.copy(group = 0x22222222L)
        val model = S3dModelSpec(
            materials = mapOf("m" to S3dMaterialSpec(texture = "7A0000F0", png = png("t.png", 0xFF0000FF.toInt()))),
            meshes = listOf(S3dMeshSpec(material = "m", parts = listOf(S3dPartSpec.Box(listOf(0.0, 0.0, 0.0), listOf(1.0, 1.0, 1.0))))),
        )
        val wrong = adapter.buildS3d(BuildS3dRequest(output("wrong.dat", tgi = tgi), model, textureGroup = 0x33333333L))
        val render = adapter.renderS3dPng(RenderS3dRequest(listOf(S3dSceneModel(wrong.outputPath, tgi)), tempDir.resolve("wrong.png").toString()))
        assertEquals(listOf("7A0000F0"), render.texturesMissing)

        val shared = adapter.buildS3d(BuildS3dRequest(output("shared.dat", tgi = tgi), model, textureGroup = 0x1ABE787DL))
        val ok = adapter.renderS3dPng(RenderS3dRequest(listOf(S3dSceneModel(shared.outputPath, tgi)), tempDir.resolve("shared.png").toString()))
        assertEquals(listOf("7AB50E44-1ABE787D-7A0000F0"), ok.texturesFound)
    }

    @Test
    fun `night view draws the night texture over the day texture with dimmed light`() {
        fun box(texture: String, png: String) = S3dModelSpec(
            materials = mapOf("m" to S3dMaterialSpec(texture = texture, png = png)),
            meshes = listOf(S3dMeshSpec(material = "m", parts = listOf(S3dPartSpec.Box(listOf(-1.0, 0.0, -1.0), listOf(1.0, 2.0, 1.0))))),
        )
        val out = output("night.dat")
        adapter.buildS3d(BuildS3dRequest(out, box("7A0000F0", png("day.png", 0xFFFF0000.toInt()))))
        // The night texture is the day instance + 0x8000 in the same group: lit yellow on the left, clear on the right.
        val lit = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until 16) for (x in 0 until 16) lit.setRGB(x, y, if (x < 8) 0xFFFFFF00.toInt() else 0)
        val litFile = tempDir.resolve("lit.png").also { ImageIO.write(lit, "png", it.toFile()) }
        adapter.buildS3d(BuildS3dRequest(
            out.copy(tgi = base.copy(instance = base.instance + 1), merge = true),
            S3dModelSpec(
                materials = mapOf("m" to S3dMaterialSpec(texture = "7A0080F0", png = litFile.toString(), pngFormat = "A8R8G8B8", alpha = "blend")),
                meshes = listOf(S3dMeshSpec(material = "m", parts = listOf(S3dPartSpec.Box(listOf(-1.0, 0.0, -1.0), listOf(1.0, 2.0, 1.0))))),
            ),
        ))
        fun pixels(night: Boolean): Set<Int> {
            val file = tempDir.resolve("night-$night.png")
            val r = adapter.renderS3dPng(RenderS3dRequest(listOf(S3dSceneModel(out.outputPath, base)), file.toString(), night = night, supersample = 1))
            assertEquals(if (night) 2 else 1, r.texturesFound.size)
            val image = ImageIO.read(file.toFile())
            return (0 until image.height).flatMap { y -> (0 until image.width).map { x -> image.getRGB(x, y) } }.filter { it ushr 24 == 255 }.toSet()
        }
        assertTrue(0xFFFF0000.toInt() in pixels(false))
        val night = pixels(true)
        // The day texture is dimmed by the night light (red 0.4255, about 109); the lit part is not dimmed.
        assertTrue(night.any { (it shr 16 and 0xFF) in 107..111 && (it shr 8 and 0xFF) == 0 }, "dimmed red")
        assertTrue(0xFFFFFF00.toInt() in night, "full yellow light")
    }

    @Test
    fun `an RKT1 family is edited per rotation and keeps the texture of each view`() {
        val family = output("family.dat", S3dVariants.RKT1)
        adapter.buildS3d(BuildS3dRequest(family, S3dModelSpec(
            materials = mapOf("m" to S3dMaterialSpec(texture = "7A0000F0")),
            meshes = listOf(S3dMeshSpec(material = "m", parts = listOf(S3dPartSpec.Box(listOf(1.0, 0.0, -1.0), listOf(3.0, 1.0, 2.0))))),
        )))
        // As in a BAT family, zoom 5 rotation 1 gets a texture of its own.
        val slot51 = base.copy(instance = base.instance + 0x410)
        adapter.editS3d(EditS3dRequest(family.outputPath, slot51, ops = listOf(S3dEditOp.RemapTextures(mapOf("7A0000F0" to "7A0000F7"))),
            output = family.copy(tgi = slot51, variants = S3dVariants.SINGLE, merge = true)))

        val edited = output("family-edited.dat", S3dVariants.RKT1)
        val result = adapter.editS3d(EditS3dRequest(family.outputPath, base, sourceVariants = S3dVariants.RKT1,
            ops = listOf(S3dEditOp.Transform(S3dTransformSpec(translate = listOf(3.0, 0.0, 0.0)))), output = edited))
        assertTrue(result.warnings.isEmpty(), result.warnings.toString())
        val zoom5 = result.entries.filter { it.zoom == 5 }.sortedBy { it.rotation }.map { it.bounds!! }
        // Rotation 0 moved east; rotation r is that turned r quarter turns, (x, z) -> (-z, x) per turn.
        assertEquals(4f, zoom5[0].min.x, 1e-4f); assertEquals(-1f, zoom5[0].min.z, 1e-4f)
        assertEquals(-2f, zoom5[1].min.x, 1e-4f); assertEquals(4f, zoom5[1].min.z, 1e-4f)
        assertEquals(-6f, zoom5[2].min.x, 1e-4f); assertEquals(-2f, zoom5[2].min.z, 1e-4f)
        assertEquals(-1f, zoom5[3].min.x, 1e-4f); assertEquals(-6f, zoom5[3].min.z, 1e-4f)
        fun texture(instance: Long) = adapter.readS3d(ReadS3dRequest(edited.outputPath, base.copy(instance = instance)))
            .matsGroups.flatMap { it.materials }.single().id
        assertEquals("7A0000F7", texture(slot51.instance))
        assertEquals("7A0000F0", texture(base.instance + 0x420))

        val error = assertFailsWith<InputError> {
            adapter.editS3d(EditS3dRequest(family.outputPath, base, sourceVariants = S3dVariants.RKT1, ops = emptyList(), output = output("x.dat", S3dVariants.ZOOMS)))
        }
        assertTrue(error.message!!.contains("rkt1"))
    }

    @Test
    fun `colour materials need an atlas texture`() {
        val error = assertFailsWith<InputError> { adapter.buildS3d(BuildS3dRequest(output("bad.dat"), propModel())) }
        assertTrue(error.message!!.contains("atlasTexture"))
    }
}
