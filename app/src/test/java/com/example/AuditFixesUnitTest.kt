package com.example

import com.example.data.YouTubeCipherSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditFixesUnitTest {

    @Test
    fun youtubeCipherSolver_extractsAndDeciphersSafelyWithoutEval() {
        val sampleJs = """
            var Xy={
              aa:function(a){a.reverse()},
              bb:function(a,b){a.splice(0,b)},
              cc:function(a,b){var c=a[0];a[0]=a[b%a.length];a[b%a.length]=c}
            };
            var Zz=function(a){a=a.split("");Xy.cc(a,3);Xy.aa(a);Xy.bb(a,1);return a.join("")};
        """.trimIndent()

        val ops = YouTubeCipherSolver.extractSigOpsFromPlayerJs(sampleJs)
        assertEquals(3, ops.size)
        // "ABCDEF" -> swap(0,3)="DBCAEF" -> reverse="FEACBD" -> splice(1)="EACBD"
        assertEquals("EACBD", YouTubeCipherSolver.applySigOps("ABCDEF", ops))

        val cipher = "url=https%3A%2F%2Frr1---sn.googlevideo.com%2Fvideoplayback%3Fitag%3D18&sp=sig&s=ABCDEF"
        val solved = YouTubeCipherSolver.decipherFormatUrl(cipher, ops)
        assertNotNull(solved)
        assertEquals("https://rr1---sn.googlevideo.com/videoplayback?itag=18&sig=EACBD", solved)
    }

    @Test
    fun youtubeCipherSolver_rejectsNonHttpsOrEmptyCipher() {
        val ops = listOf(YouTubeCipherSolver.SigOp.Reverse)
        assertNull(YouTubeCipherSolver.decipherFormatUrl("url=http%3A%2F%2Fexample.com%2Fv.mp4&s=ABC", ops))
        assertNull(YouTubeCipherSolver.decipherFormatUrl("", ops))
        assertTrue(YouTubeCipherSolver.extractSigOpsFromPlayerJs("var x = 1;").isEmpty())
    }
}
