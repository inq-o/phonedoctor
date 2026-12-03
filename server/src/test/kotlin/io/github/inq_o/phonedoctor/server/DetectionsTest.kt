package io.github.inq_o.phonedoctor.server

import io.ktor.client.request.header
import io.ktor.http.HttpMethod.Companion.Post
import io.ktor.http.HttpStatusCode
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.Test
import kotlin.test.assertEquals

class DetectionsTest {
    private val cert = "ab".repeat(32)
    private fun item(pkg: String = "com.kakao.talk", cls: String = "com.kakao.talk.vox.VoxActivity", count: Int = 1, removed: Boolean = false) =
        """{"packageName":"$pkg","versionCode":7,"signingCertSha256":"$cert","className":"$cls","count":$count,"removed":$removed}"""
    private fun report(vararg items: String, manufacturer: String = "samsung", sdk: Int = 34, detector: String = "usage-fx0-r7") =
        """{"detectorVersion":"$detector","manufacturer":"$manufacturer","sdkInt":$sdk,"items":[${items.joinToString(",")}]}"""

    private fun rows() = transaction(TestDb.db) { DetectionStats.selectAll().toList() }

    @Test
    fun `로그인 없이 App Check만으로 받고 같은 줄은 더하기만 한다`() = serverTest {
        val r = report(item(count = 1), item(pkg = "com.ad.cleaner", cls = "com.ad.cleaner.AdActivity", count = 4))
        assertEquals(HttpStatusCode.Accepted, client.api(Post, "/feedback/detections", token = null, key = null, body = r).status)
        // 로그인 토큰을 보내도 보지 않는다 (없는 사용자여도 받음)
        assertEquals(HttpStatusCode.Accepted, client.api(Post, "/feedback/detections", token = "garbage", key = null, body = report(item(count = 2))).status)
        val all = rows()
        assertEquals(2, all.size)
        val kakao = all.single { it[DetectionStats.packageName] == "com.kakao.talk" }
        assertEquals(3L, kakao[DetectionStats.events])
        assertEquals(2, kakao[DetectionStats.reports])
        assertEquals(0, kakao[DetectionStats.overDays])
        val ad = all.single { it[DetectionStats.packageName] == "com.ad.cleaner" }
        assertEquals(1, ad[DetectionStats.overDays])
        assertEquals("samsung", ad[DetectionStats.manufacturer])
        assertEquals(34, ad[DetectionStats.sdkInt])
    }

    @Test
    fun `지운 앱과 제조사가 다르면 따로 센다`() = serverTest {
        client.api(Post, "/feedback/detections", token = null, key = null, body = report(item(removed = true)))
        client.api(Post, "/feedback/detections", token = null, key = null, body = report(item(), manufacturer = "google"))
        client.api(Post, "/feedback/detections", token = null, key = null, body = report(item()))
        assertEquals(3, rows().size)
    }

    @Test
    fun `App Check가 없거나 틀리면 401`() = serverTest {
        assertEquals(HttpStatusCode.Unauthorized, client.api(Post, "/feedback/detections", token = null, key = null, appCheck = null, body = report(item())).status)
        assertEquals(HttpStatusCode.Unauthorized, client.api(Post, "/feedback/detections", token = null, key = null, appCheck = "bad", body = report(item())).status)
    }

    @Test
    fun `형식이 틀리면 400`() = serverTest {
        val bad = listOf(
            report(), // 빈 줄
            report(*Array(DETECTION_ITEMS_MAX + 1) { item() }),
            report(item(), manufacturer = "Samsung"), // 대문자
            report(item(), sdk = 25),
            report(item(), detector = "x".repeat(65)),
            report(item(pkg = "no dots")),
            report(item(cls = "com.x.Bad-Name")),
            report(item(count = 0)),
            report(item(count = 1001)),
            report(item().replace(cert, "XYZ")),
        )
        for (body in bad) {
            assertEquals(HttpStatusCode.BadRequest, client.api(Post, "/feedback/detections", token = null, key = null, body = body).status, body.take(120))
        }
        assertEquals(0, rows().size)
        // 안쪽 클래스($)는 받는다
        assertEquals(HttpStatusCode.Accepted, client.api(Post, "/feedback/detections", token = null, key = null, body = report(item(cls = "com.x.Outer\$Inner"))).status)
    }

    @Test
    fun `큰 본문과 잦은 보고는 막는다`() = serverTest {
        val big = report(item()).replace("\"items\"", "\"pad\":\"${"x".repeat(40_000)}\",\"items\"")
        assertEquals(HttpStatusCode.PayloadTooLarge, client.api(Post, "/feedback/detections", token = null, key = null, body = big).status)
        val from: io.ktor.client.request.HttpRequestBuilder.() -> Unit = { header("X-Forwarded-For", "203.0.113.7") }
        repeat(30) {
            assertEquals(HttpStatusCode.Accepted, client.api(Post, "/feedback/detections", token = null, key = null, body = report(item()), extra = from).status)
        }
        assertEquals(HttpStatusCode.TooManyRequests, client.api(Post, "/feedback/detections", token = null, key = null, body = report(item()), extra = from).status)
    }
}
