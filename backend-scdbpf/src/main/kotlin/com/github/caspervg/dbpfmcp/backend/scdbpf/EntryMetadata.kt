package com.github.caspervg.dbpfmcp.backend.scdbpf

import io.github.memo33.scdbpf.RawEntry
import io.github.memo33.scdbpf.StreamedEntry

/** scdbpf detects QFS from the first nine bytes, including its S3D signature exception. */
internal fun StreamedEntry.isCompressed(): Boolean {
    val input = input()
    try {
        val header = ByteArray(9)
        var count = 0
        while (count < header.size) {
            val read = input.readBlock(header, count, header.size - count)
            if (read < 0) break
            count += read
        }
        return RawEntry(tgi(), header.copyOf(count)).compressed()
    } finally {
        input.close()
    }
}
