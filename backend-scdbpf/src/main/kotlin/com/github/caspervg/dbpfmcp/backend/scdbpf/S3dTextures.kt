package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.InputError
import com.github.caspervg.dbpfmcp.core.Tgi
import io.github.memo33.scdbpf.BufferedEntry
import io.github.memo33.scdbpf.DbpfFile
import io.github.memo33.scdbpf.DbpfType
import io.github.memo33.scdbpf.compat.ExceptionHandler
import io.github.memo33.scdbpf.Fsh
import io.github.memo33.scdbpf.StreamedEntry
import scala.jdk.javaapi.CollectionConverters
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory

/** ARGB pixels, row 0 at the top. */
internal class TextureImage(val width: Int, val height: Int, val argb: IntArray) {
    fun toBufferedImage(): BufferedImage =
        BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).also { it.setRGB(0, 0, width, height, argb, 0, width) }
}

internal class FoundTexture(val image: TextureImage, val tgi: Tgi, val packagePath: Path)

/**
 * FSH textures by instance, as models use them: first the model's own package, then [texturePaths] in the
 * given order. A folder is searched in game load order with the last-loaded file first, because it wins.
 * Groups as SC4PIM-X searches them: the S3D's own group, then Maxis' model
 * texture group 0x1ABE787D. Maxis models (group 0xBADB57F1) use 0x1ABE787D only.
 * An FSH with the same instance in another group is a different texture.
 */
internal class S3dTextureLibrary(
    private val handler: ExceptionHandler,
    texturePaths: List<String>,
    private val warnings: MutableList<String>,
) {
    private val searchPaths: List<Path> by lazy {
        texturePaths.flatMap { text ->
            val path = Path.of(text).toAbsolutePath().normalize()
            when {
                path.isDirectory() -> PluginLoadOrder.files(path, warnings).filter(PluginLoadOrder::hasDbpfSignature).reversed()
                Files.isRegularFile(path) -> listOf(path)
                else -> throw InputError("Texture path does not exist: $path")
            }
        }
    }
    private val indexes = HashMap<Path, Map<Long, List<StreamedEntry>>>()
    private val images = HashMap<Pair<Path, Tgi>, TextureImage?>()

    fun find(modelPackage: Path, s3dGroup: Long, instance: Long): FoundTexture? {
        val groups = if (s3dGroup == MAXIS_MODEL_GROUP || s3dGroup == MODEL_TEXTURE_GROUP) listOf(MODEL_TEXTURE_GROUP)
        else listOf(s3dGroup, MODEL_TEXTURE_GROUP)
        val packages = listOf(modelPackage.toAbsolutePath().normalize()) + searchPaths
        for (group in groups) for (pkg in packages) {
            val entry = index(pkg)[instance]?.firstOrNull { tgiOf(it).group == group } ?: continue
            val tgi = tgiOf(entry)
            val image = images.getOrPut(pkg to tgi) { decode(entry, tgi, pkg) } ?: continue
            return FoundTexture(image, tgi, pkg)
        }
        return null
    }

    /** The night texture of [day]: instance + 0x8000 in the same group (the RKT1 convention that SC4PIM-X and the plop renderer use). */
    fun findNight(modelPackage: Path, day: FoundTexture): FoundTexture? {
        val tgi = day.tgi.copy(instance = (day.tgi.instance + NIGHT_OFFSET) and 0xFFFF_FFFFL)
        for (pkg in listOf(modelPackage.toAbsolutePath().normalize()) + searchPaths) {
            val entry = index(pkg)[tgi.instance]?.firstOrNull { tgiOf(it).group == tgi.group } ?: continue
            val image = images.getOrPut(pkg to tgi) { decode(entry, tgi, pkg) } ?: continue
            return FoundTexture(image, tgi, pkg)
        }
        return null
    }

    private fun index(pkg: Path): Map<Long, List<StreamedEntry>> = indexes.getOrPut(pkg) {
        try {
            val dbpf = DbpfFile.read(pkg.toFile(), handler) as io.github.memo33.scdbpf.DbpfFile
            CollectionConverters.asJava(dbpf.entries()).map { it as StreamedEntry }
                .filter { tgiOf(it).type == FSH_TYPE }
                .groupBy { tgiOf(it).instance }
        } catch (exception: Exception) {
            warnings += "Cannot read $pkg for textures: ${exception.message}"
            emptyMap()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun decode(entry: StreamedEntry, tgi: Tgi, pkg: Path): TextureImage? = try {
        val buffered = entry.toBufferedEntry(handler) as BufferedEntry<DbpfType>
        val fsh = (buffered.convert(handler, Fsh.contentConverter()) as BufferedEntry<Fsh>).content()
        val element = CollectionConverters.asJava(fsh.elements()).first()
        val image = CollectionConverters.asJava(element.images()).first()
        val w = image.width()
        val h = image.height()
        val argb = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val c = image.apply(x, y)
            argb[y * w + x] = ((c.alpha().toInt() and 0xFF) shl 24) or ((c.red().toInt() and 0xFF) shl 16) or
                ((c.green().toInt() and 0xFF) shl 8) or (c.blue().toInt() and 0xFF)
        }
        TextureImage(w, h, argb)
    } catch (exception: Exception) {
        warnings += "Cannot decode texture ${formatTgi(tgi)} in $pkg: ${exception.message}"
        null
    }

    companion object {
        const val FSH_TYPE = 0x7AB50E44L
        const val MAXIS_MODEL_GROUP = 0xBADB57F1L
        const val NIGHT_OFFSET = 0x8000L
        const val MODEL_TEXTURE_GROUP = 0x1ABE787DL

        fun tgiOf(entry: StreamedEntry): Tgi = entry.tgi().let {
            Tgi(
                (it.tid() as Number).toLong() and 0xFFFF_FFFFL,
                (it.gid() as Number).toLong() and 0xFFFF_FFFFL,
                (it.iid() as Number).toLong() and 0xFFFF_FFFFL,
            )
        }

        fun formatTgi(tgi: Tgi) = "%08X-%08X-%08X".format(tgi.type, tgi.group, tgi.instance)
    }
}
