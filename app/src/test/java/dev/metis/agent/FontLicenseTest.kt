package dev.metis.agent

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FontLicenseTest {
    @Test
    fun `bundled OFL fonts and license texts exist without internet permission`() {
        val projectDir = File(requireNotNull(System.getProperty("metis.projectDir")))
        val fontDir = File(projectDir, "src/main/res/font")
        val requiredFonts = listOf(
            "plus_jakarta_sans_regular.ttf",
            "plus_jakarta_sans_medium.ttf",
            "plus_jakarta_sans_semibold.ttf",
            "instrument_serif_regular.ttf",
        )
        requiredFonts.forEach { fileName ->
            val fontFile = File(fontDir, fileName)
            assertTrue("Missing bundled font $fileName", fontFile.exists() && fontFile.length() > 0)
        }

        val rawDir = File(projectDir, "src/main/res/raw")
        listOf("plus_jakarta_sans_ofl.txt", "instrument_serif_ofl.txt").forEach { licenseName ->
            val licenseFile = File(rawDir, licenseName)
            assertTrue("Missing bundled license $licenseName", licenseFile.exists())
            val text = licenseFile.readText()
            assertTrue(
                "License $licenseName must include SIL OFL 1.1 header",
                text.contains("SIL OPEN FONT LICENSE Version 1.1"),
            )
        }

        val manifest = File(projectDir, "src/main/AndroidManifest.xml").readText()
        assertFalse("METIS must not declare INTERNET permission", manifest.contains("android.permission.INTERNET"))
    }
}
