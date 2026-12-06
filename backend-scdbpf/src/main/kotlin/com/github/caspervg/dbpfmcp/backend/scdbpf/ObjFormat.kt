package com.github.caspervg.dbpfmcp.backend.scdbpf

import com.github.caspervg.dbpfmcp.core.InputError
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale

/** Faces of one OBJ object or group with one OBJ material. */
internal class ObjChunk(val objectName: String?, val groupName: String?, val material: String?, val vertices: List<MVertex>, val indices: List<Int>)

/**
 * Wavefront OBJ in SC4 model space (x east, y up, z south, metres). OBJ texture rows count from the bottom
 * and S3D rows from the top, so v is flipped both ways.
 */
internal object ObjFormat {
    fun read(path: Path): List<ObjChunk> {
        if (!Files.isRegularFile(path)) throw InputError("OBJ file does not exist: $path")
        val positions = ArrayList<DoubleArray>()
        val uvs = ArrayList<DoubleArray>()
        val normals = ArrayList<DoubleArray>()
        var objectName: String? = null
        var groupName: String? = null
        var material: String? = null
        val chunks = LinkedHashMap<Triple<String?, String?, String?>, Pair<ArrayList<MVertex>, ArrayList<Int>>>()
        val shared = HashMap<Triple<String?, String?, String?>, HashMap<List<Any>, Int>>()
        Files.readAllLines(path).forEachIndexed { lineIndex, raw ->
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) return@forEachIndexed
            val parts = line.split(Regex("\\s+"))
            fun numbers(count: Int) = try {
                DoubleArray(count) { parts.getOrNull(it + 1)?.toDouble() ?: 0.0 }
            } catch (exception: NumberFormatException) {
                throw InputError("$path line ${lineIndex + 1}: bad number")
            }
            when (parts[0]) {
                "v" -> positions += numbers(3)
                "vt" -> uvs += numbers(2)
                "vn" -> normals += numbers(3)
                "o" -> { objectName = parts.drop(1).joinToString(" "); groupName = null }
                "g" -> groupName = parts.drop(1).joinToString(" ")
                "usemtl" -> material = parts.drop(1).joinToString(" ")
                "f" -> {
                    val corners = parts.drop(1).map { token ->
                        val ids = token.split('/')
                        fun ref(k: Int, size: Int): Int? {
                            val text = ids.getOrNull(k)?.takeIf { it.isNotEmpty() } ?: return null
                            val n = text.toIntOrNull() ?: throw InputError("$path line ${lineIndex + 1}: bad face index $token")
                            val i = if (n < 0) size + n else n - 1
                            if (i !in 0 until size) throw InputError("$path line ${lineIndex + 1}: face index $token is out of range")
                            return i
                        }
                        Triple(ref(0, positions.size)!!, ref(1, uvs.size), ref(2, normals.size))
                    }
                    if (corners.size < 3) return@forEachIndexed
                    val key = Triple(objectName, groupName, material)
                    val (vertices, indices) = chunks.getOrPut(key) { ArrayList<MVertex>() to ArrayList() }
                    val ids = shared.getOrPut(key) { HashMap() }
                    val p0 = positions[corners[0].first]
                    val faceNormal = (1 until corners.size - 1).map { k ->
                        val p1 = positions[corners[k].first]
                        val p2 = positions[corners[k + 1].first]
                        val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
                        val vx = p2[0] - p0[0]; val vy = p2[1] - p0[1]; val vz = p2[2] - p0[2]
                        doubleArrayOf(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx)
                    }.reduce { a, b -> doubleArrayOf(a[0] + b[0], a[1] + b[1], a[2] + b[2]) }.let { normalize(it[0], it[1], it[2]) }
                    val faceIds = corners.map { (p, t, n) ->
                        val normal = n?.let { normals[it] }?.let { normalize(it[0], it[1], it[2]) } ?: faceNormal
                        // Without OBJ normals, corners of one flat face direction share a vertex (flat shading).
                        val shareKey = listOf(p, t ?: -1, n ?: -1, if (n == null) faceNormal.map { (it * 1e4).toLong() } else emptyList())
                        ids.getOrPut(shareKey) {
                            val pos = positions[p]
                            val uv = t?.let { uvs[it] } ?: doubleArrayOf(0.0, 0.0)
                            vertices += MVertex(pos[0], pos[1], pos[2], uv[0], 1 - uv[1], normal[0], normal[1], normal[2])
                            vertices.size - 1
                        }
                    }
                    for (k in 1 until faceIds.size - 1) indices += listOf(faceIds[0], faceIds[k], faceIds[k + 1])
                }
            }
        }
        return chunks.map { (key, value) -> ObjChunk(key.first, key.second, key.third, value.first, value.second) }
    }

    /** One OBJ object per mesh; materials are named by [materialName]. Returns the OBJ text. */
    fun write(meshes: List<Pair<String, MFrame>>, mtlFileName: String, materialName: (MFrame) -> String): String {
        val out = StringBuilder()
        out.append("# Written by dbpf-mcp export_s3d_obj. Units: metres; x east, y up, z south.\n")
        out.append("mtllib ").append(mtlFileName).append('\n')
        var base = 1
        for ((name, frame) in meshes) {
            if (frame.indices.isEmpty()) continue
            out.append("o ").append(name).append('\n')
            out.append("usemtl ").append(materialName(frame)).append('\n')
            for (v in frame.vertices) out.append(String.format(Locale.ROOT, "v %.6f %.6f %.6f\n", v.x, v.y, v.z))
            for (v in frame.vertices) out.append(String.format(Locale.ROOT, "vt %.6f %.6f\n", v.u, 1 - v.v))
            for (t in 0 until frame.indices.size / 3) {
                out.append('f')
                for (k in 0 until 3) {
                    val i = frame.indices[3 * t + k] + base
                    out.append(' ').append(i).append('/').append(i)
                }
                out.append('\n')
            }
            base += frame.vertices.size
        }
        return out.toString()
    }
}
