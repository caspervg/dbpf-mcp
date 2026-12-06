package com.github.caspervg.dbpfmcp.backend.scdbpf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RulParserTest {
    private val rul0 = """
        [Ordering]
        RotationRing = 0x100, 0x10100
        AddTypes = 0x200

        [HighwayIntersectionInfo_0x00000100]
        ; a road piece with a check cell east of it
        Piece = 0.0, 0.0, 0, 0, 0x11110000
        CellLayout = ab<
        CellLayout = ^.
        CheckType = a - road: 0x02000200
        CheckType = b - road: 0x00020000 check
        AutoTileBase = 0x55550000
        Costs = 10

        [HighwayIntersectionInfo_0x00010100]
        CopyFrom = 0x100
        Rotate = 1

        [HighwayIntersectionInfo_0x00000050]
        CopyFrom = 0x100

        [HighwayIntersectionInfo_0x00000100]
        Costs = 99
    """.trimIndent()

    @Test
    fun `rul0 resolves CopyFrom and Rotate the way the game loads them`() {
        val parsed = parseRul0(rul0)
        assertEquals(3, parsed.pieceCount)

        val base = parsed.render(0x100)!!
        assertTrue("CellLayout = ab<" in base, base.joinToString("\n"))
        assertTrue("Tiles: (0,0) 0x55550000 rot 0" in base, base.joinToString("\n"))
        assertTrue(base.any { it.startsWith("AutoTileBase = 0x55550000; Costs = 10") }, base.joinToString("\n"))
        assertTrue("RotationRing: 0x00000100, 0x00010100" in base, base.joinToString("\n"))

        // A quarter turn: (x, z) -> (-z, x). The check cell moves from east to south, edges move W->N.
        val turned = parsed.render(0x10100)!!
        assertEquals(
            listOf(
                "[HighwayIntersectionInfo_0x00010100] line 15",
                "Resolved from: CopyFrom 0x00000100, Rotate 1",
                "Piece = 0.0, 0.0, 1, 0, 0x11110000",
                "CellLayout = a<",
                "CellLayout = b",
                "CellLayout = ^",
                "CheckType = a - road: 0x00020002",
                "CheckType = b - road: 0x02000000 check",
                "Tiles: (0,0) 0x55550000 rot 1",
                "AutoTileBase = 0x55550000; Costs = 10",
                "RotationRing: 0x00000100, 0x00010100",
                "AddTypes: 0x00000200",
            ),
            turned,
        )

        // 0x50 sorts before 0x100, so its CopyFrom has nothing to copy yet.
        val early = parsed.render(0x50)!!
        assertTrue(early[1].contains("ignored"), early.joinToString("\n"))

        // The second 0x100 section is a duplicate. The first one wins.
        assertEquals(listOf(0x100L to listOf(5, 22)), parsed.duplicates)
        assertNull(parsed.render(0x999))

        assertEquals(
            listOf(
                "L5 [HighwayIntersectionInfo_0x00000100] autotilebase, tile at 0,0",
                "L15 [HighwayIntersectionInfo_0x00010100] autotilebase, tile at 0,0",
            ),
            parsed.search(0x55550000),
        )
    }

    @Test
    fun `rul1 lines keep their section and text`() {
        val lines = parseRul1(
            """
            [RoadRailIntersectionSolutions]
            ; comment
            rot0=0x02000200,0x00020002,0x03010100,0,0
            rot1=0x00020002,0x02000200,0x03010100,1,0
            """.trimIndent(),
        ).toList()
        assertEquals(2, lines.size)
        assertEquals("L4 [RoadRailIntersectionSolutions] rot1=0x00020002,0x02000200,0x03010100,1,0", lines[1].render())
        assertEquals(RulTile(0x03010100, 1, false), lines[1].tiles.single())
    }

    @Test
    fun `rul2 groups a pair with its 180-degree spelling and flags malformed lines`() {
        val lines = parseRul2(
            """
            ;### next file: Sec1a_Maxis.txt ###
            [RuleOverrides]
            0x03002200,0,0,0x03031600,3,0=0,0,0,0,0,0
            0x03031600,1,0,0x03002200,2,0=0,0,0,0,0,0
            0x03002200,0,0,0x03031600,3,0=0x1,0,0,0x2,0,0
            0x03031600,3,0,0x03002200,0,1=0
            """.trimIndent(),
        ).toList()
        assertEquals(4, lines.size)
        assertEquals("L3 [Sec1a_Maxis.txt] 0x03002200,0,0,0x03031600,3,0=0,0,0,0,0,0", lines[0].render())
        assertTrue(lines[3].tiles.isEmpty())

        // Line 4 is line 3 turned 180 degrees: tiles swap places and both turn by 2.
        val (pair3, result3) = rul2Normalized(lines[0].tiles)
        val (pair4, result4) = rul2Normalized(lines[1].tiles)
        val (pair5, result5) = rul2Normalized(lines[2].tiles)
        assertEquals(pair3, pair4)
        assertEquals(result3, result4)
        assertEquals(pair3, pair5)
        assertTrue(result3 != result5)
    }
}
