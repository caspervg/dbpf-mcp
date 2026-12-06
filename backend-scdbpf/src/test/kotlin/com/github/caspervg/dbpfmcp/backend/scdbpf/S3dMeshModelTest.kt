package com.github.caspervg.dbpfmcp.backend.scdbpf

import io.github.memo33.scdbpf.S3d
import scala.jdk.javaapi.CollectionConverters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class S3dMeshModelTest {
    private val material = S3d.MatsGroup(
        S3dMeshModel.flags(0x2B), S3dMeshModel.matsFunc(4), S3dMeshModel.matsFunc(3), S3dMeshModel.matsBlend(1),
        S3dMeshModel.matsBlend(0), 0x7FFF.toShort(), 0, 0.toByte(),
        S3dMeshModel.seq(listOf(S3d.Material(1, S3dMeshModel.wrapMode(3), S3dMeshModel.wrapMode(3), S3dMeshModel.magFilter(0), S3dMeshModel.minFilter(0), 0, 0, scala.Option.empty()))),
    )

    private fun quad(y: Double) = listOf(
        MVertex(0.0, y, 0.0, 0.0, 0.0), MVertex(0.0, y, 1.0, 0.0, 1.0), MVertex(1.0, y, 1.0, 1.0, 1.0), MVertex(1.0, y, 0.0, 1.0, 0.0),
    )

    @Test
    fun `a frame without geometry is written as block 0xFFFF and read back empty`() {
        val visible = MFrame(quad(0.0), listOf(0, 1, 2, 0, 2, 3), material)
        val hidden = MFrame(emptyList(), emptyList(), material)
        val model = MModel(listOf(MMesh("Blink", 0, listOf(visible, hidden))), 2, 10, S3dMeshModel.PLAY_PINGPONG, 0f)

        val s3d = S3dMeshModel.toS3d(model)
        val blocks = CollectionConverters.asJava(s3d.anim().groups()).single().vertBlock().let { CollectionConverters.asJava(it) }
        assertEquals(listOf(0, 0xFFFF), blocks.map { (it as Number).toInt() })
        assertEquals(2, s3d.anim().playMode().id())

        val back = S3dMeshModel.fromS3d(s3d)
        assertEquals(6, back.meshes.single().frames[0].indices.size)
        assertTrue(back.meshes.single().frames[1].indices.isEmpty())
    }

    @Test
    fun `strips and fans become triangle lists and equal blocks are shared`() {
        val verts = S3d.VertGroup(S3dMeshModel.seq(quad(0.0).map { S3d.Vert(it.x.toFloat(), it.y.toFloat(), it.z.toFloat(), it.u.toFloat(), it.v.toFloat()) }))
        val indices = S3d.IndxGroup(S3dMeshModel.seq<Any>(listOf(0, 1, 3, 2)) as scala.collection.immutable.IndexedSeq<Any>)
        val strip = S3d.PrimGroup(S3dMeshModel.seq(listOf(S3d.Prim(io.github.memo33.scdbpf.S3d.`PrimType$`.`MODULE$`.apply(1), 0, 4))))
        @Suppress("UNCHECKED_CAST")
        fun ints(vararg v: Int) = S3dMeshModel.seq(v.toList()) as scala.collection.immutable.IndexedSeq<Any>
        val anim = S3d.AnimGroup(ints(0), ints(0), ints(0), ints(0), scala.Option.empty(), 0)
        val source = S3d.apply(
            S3dMeshModel.seq(listOf(verts)), S3dMeshModel.seq(listOf(indices)), S3dMeshModel.seq(listOf(strip)),
            S3dMeshModel.seq(listOf(material)), S3dMeshModel.seq(listOf(anim, anim)), S3dMeshModel.seq(emptyList()), S3dMeshModel.seq(emptyList()),
        )
        val model = S3dMeshModel.fromS3d(source)
        assertEquals(listOf(0, 1, 3, 3, 1, 2), model.meshes[0].frames[0].indices)

        val written = S3dMeshModel.toS3d(model)
        assertEquals(1, written.vert().size())                 // both meshes share one vertex block
        assertEquals(1, written.indx().size())
    }

    @Test
    fun `a static mesh above the group size limit is split`() {
        val vertices = ArrayList<MVertex>()
        val indices = ArrayList<Int>()
        repeat(9000) { k ->
            val base = vertices.size
            vertices += quad(k.toDouble())
            indices += listOf(base, base + 1, base + 2, base, base + 2, base + 3)
        }
        val model = MModel(listOf(MMesh("Big", 0, listOf(MFrame(vertices, indices, material)))), 1, 30, S3dMeshModel.PLAY_LOOP, 0f)
        val back = S3dMeshModel.fromS3d(S3dMeshModel.toS3d(model))
        assertTrue(back.meshes.size >= 2)
        assertEquals(indices.size, back.meshes.sumOf { it.frames[0].indices.size })
        assertTrue(back.meshes.all { it.frames[0].vertices.size <= S3dMeshModel.MAX_GROUP_SIZE && it.frames[0].indices.size <= S3dMeshModel.MAX_GROUP_SIZE })
    }

    @Test
    fun `a concave outline is triangulated with all faces up`() {
        val outline = listOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(4.0, 0.0), doubleArrayOf(4.0, 4.0), doubleArrayOf(2.0, 1.0), doubleArrayOf(0.0, 4.0))
        val tris = S3dGeometry.triangulate(outline)
        assertEquals(9, tris.size)
        val area = tris.chunked(3).sumOf { (a, b, c) ->
            val v = listOf(a, b, c).map { MVertex(outline[it][0], 0.0, outline[it][1], 0.0, 0.0) }
            val n = faceNormal(v[0], v[1], v[2])
            assertTrue(n[1] > 0.99, "face points up")
            val (p, q, r) = listOf(a, b, c).map { outline[it] }
            kotlin.math.abs((q[0] - p[0]) * (r[1] - p[1]) - (q[1] - p[1]) * (r[0] - p[0])) / 2
        }
        assertEquals(10.0, area, 1e-9)                         // 16 minus the notch of 6
    }
}
