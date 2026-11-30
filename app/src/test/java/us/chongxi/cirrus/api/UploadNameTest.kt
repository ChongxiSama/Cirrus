package us.chongxi.cirrus.api

import org.junit.Assert.assertEquals
import org.junit.Test

/** Shared-file providers are untrusted input: the upload name must be cleaned before it is used. */
class UploadNameTest {
    @Test fun keepsOnlyTheBaseName() {
        assertEquals("report.txt", sanitizedUploadName("content://com.example.provider/report.txt"))
        assertEquals("a.txt", sanitizedUploadName("C:\\Users\\me\\a.txt"))
    }

    @Test fun removesControlCharacters() {
        assertEquals("ab.txt", sanitizedUploadName("a\u0000b.txt"))
        assertEquals("ab.txt", sanitizedUploadName("a\r\nb.txt"))
    }

    @Test fun fallsBackWhenNothingUsableRemains() {
        assertEquals("上传文件", sanitizedUploadName(null))
        assertEquals("上传文件", sanitizedUploadName("   "))
        assertEquals("上传文件", sanitizedUploadName("\u0000\u0001"))
    }

    @Test fun capsTheNameLength() {
        assertEquals(255, sanitizedUploadName("a".repeat(400)).length)
    }
}
