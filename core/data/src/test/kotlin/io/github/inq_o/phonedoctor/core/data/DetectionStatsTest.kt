package io.github.inq_o.phonedoctor.core.data

import io.github.inq_o.phonedoctor.core.database.ScreenDailyCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionStatsTest {
    private val cert = "ab".repeat(32)
    private fun row(pkg: String, cls: String = "$pkg.Main", n: Int = 1, version: String = "usage-fx0-r7", c: String = cert) =
        ScreenDailyCount(pkg, c, 7, cls, version, n)

    @Test
    fun `제조사는 서버 형식으로 바꾼다`() {
        assertEquals("samsung", DetectionStatsRepository.manufacturer("Samsung"))
        assertEquals("lge-x", DetectionStatsRepository.manufacturer("LGE/X"))
        assertEquals("unknown", DetectionStatsRepository.manufacturer(""))
        assertEquals(32, DetectionStatsRepository.manufacturer("a".repeat(40)).length)
    }

    @Test
    fun `판정기 판별로 나누고 50줄씩 자르며 지운 앱을 표시한다`() {
        val rows = (1..60).map { row("com.app$it") } + row("com.old", version = "usage-v1") + row("com.kakao.talk", n = 2)
        val reports = DetectionStatsRepository.reports(rows, removed = setOf("com.kakao.talk"), manufacturer = "samsung", sdkInt = 34)
        assertEquals(3, reports.size)
        assertEquals(listOf(50, 11, 1), reports.map { it.items.size })
        assertTrue(reports.all { it.manufacturer == "samsung" && it.sdkInt == 34 })
        val kakao = reports.flatMap { it.items }.single { it.packageName == "com.kakao.talk" }
        assertTrue(kakao.removed)
        assertEquals(2, kakao.count)
        assertFalse(reports.flatMap { it.items }.single { it.packageName == "com.old" }.removed)
    }

    @Test
    fun `서버 형식에 맞지 않는 줄은 뺀다`() {
        val rows = listOf(row("com.ok"), row("com.bad", cls = "com.bad.Bad-Name"), row("com.cert", c = "XYZ"), row("com.zero", n = 0))
        val items = DetectionStatsRepository.reports(rows, emptySet(), "samsung", 34).flatMap { it.items }
        assertEquals(listOf("com.ok"), items.map { it.packageName })
        assertTrue(DetectionStatsRepository.reports(emptyList(), emptySet(), "samsung", 34).isEmpty())
    }
}
