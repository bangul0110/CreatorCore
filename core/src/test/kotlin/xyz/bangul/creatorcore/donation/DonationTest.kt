package xyz.bangul.creatorcore.donation

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.WebSocket
import java.lang.reflect.Proxy
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class DonationTest {
    @Test
    fun `token provider reuses valid tokens and refreshes with the latest refresh token`() {
        var now = 0L
        val refreshes = mutableListOf<String>()
        val provider = refreshingAccessToken(
            DonationTokens("access-1", "refresh-1", 100),
            refresh = { token ->
                refreshes += token
                val next = refreshes.size + 1
                DonationTokens("access-$next", "refresh-$next", 100)
            },
            nanoTime = { TimeUnit.SECONDS.toNanos(now) },
        )

        assertEquals("access-1", provider())
        now = 49
        assertEquals("access-1", provider())
        now = 50
        assertEquals("access-2", provider())
        assertEquals("access-2", provider())
        now = 100
        assertEquals("access-3", provider())
        assertEquals(listOf("refresh-1", "refresh-2"), refreshes)
    }

    @Test
    fun `callbacks use the supplied executor and queued events are skipped after close`() {
        val pending = ArrayDeque<Runnable>()
        val received = mutableListOf<Donation>()
        val errors = mutableListOf<DonationException>()
        val connection = DonationConnection(
            platform = DonationPlatform.CHZZK,
            accessToken = { error("This test does not connect") },
            callbackExecutor = Executor { pending.addLast(it) },
            onDonation = received::add,
            onError = errors::add,
        )
        val payload = JSONObject("""{"donationType":"CHAT","channelId":"channel","payAmount":"1000"}""")

        connection.receive(payload)
        assertEquals(0, received.size)
        pending.removeFirst().run()
        assertEquals(1_000L, received.single().amount)

        connection.receive(payload)
        connection.close()
        pending.removeFirst().run()
        assertEquals(1, received.size)
        assertEquals(emptyList<DonationException>(), errors)
    }

    @Test
    fun `CHZZK and CIME amounts retain their original units`() {
        val chzzk = decodeDonation(DonationPlatform.CHZZK, JSONObject("""
            {"donationType":"CHAT","channelId":"channel","donatorChannelId":"donor",
             "donatorNickname":"Bangul","payAmount":"10000","donationText":"hello"}
        """.trimIndent()))
        assertEquals(DonationUnit.KRW, chzzk.unit)
        assertEquals(10_000L, chzzk.amount)
        assertEquals("hello", chzzk.message)

        val body = decodeCimeMessage(JSONObject("""
            {"event":"DONATION","data":{"donationType":"CHEERING","channelId":"channel",
             "donatorChannelId":null,"donatorNickname":null,"payAmountNumber":150}}
        """.trimIndent()))!!
        val cime = decodeDonation(DonationPlatform.CIME, body)
        assertEquals(DonationUnit.BEAM, cime.unit)
        assertEquals(150L, cime.amount)
        assertNull(cime.donorNickname)
        assertNull(cime.message)
        assertNull(decodeCimeMessage(JSONObject("""{"event":"CHAT","data":{}}""")))
        assertThrows(DonationException::class.java) {
            decodeDonation(DonationPlatform.CHZZK, JSONObject("""{"donationType":"CHAT","channelId":"channel","payAmount":"-1"}"""))
        }
    }

    @Test
    fun `CIME accepts fragmented messages and clears the heartbeat on pong`() {
        val received = mutableListOf<JSONObject>()
        val errors = mutableListOf<DonationException>()
        val listener = CimeListener(received::add, errors::add)
        val socket = Proxy.newProxyInstance(WebSocket::class.java.classLoader, arrayOf(WebSocket::class.java)) { _, method, _ ->
            check(method.name == "request")
            null
        } as WebSocket

        listener.onText(socket, """{"event":"DON""", false)
        assertEquals(0, received.size)
        listener.onText(socket, """ATION","data":{}}""", true)
        assertEquals("DONATION", received.single().getString("event"))
        listener.awaitingPong.set(true)
        listener.onText(socket, """{"action":"PONG"}""", true)
        assertFalse(listener.awaitingPong.get())
        assertEquals(1, received.size)
        assertEquals(0, errors.size)
    }

    @Test
    fun `session REST calls use bearer auth and encode the subscription key`() {
        val requests = LinkedBlockingQueue<List<String?>>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                val auth = it.requestHeaders.getFirst("Authorization")
                requests.add(listOf(it.requestMethod, it.requestURI.toASCIIString(), auth))
                if (auth != "Bearer test-token") {
                    it.sendResponseHeaders(401, -1)
                } else if (it.requestMethod == "GET") {
                    val body = """{"code":200,"content":{"url":"wss://example.invalid/?sessionKey=a%2Bb%2Fc"}}""".toByteArray()
                    it.sendResponseHeaders(200, body.size.toLong())
                    it.responseBody.write(body)
                } else {
                    it.sendResponseHeaders(200, -1)
                }
            }
        }
        server.start()
        try {
            val api = OpenApi(DonationPlatform.CIME, base = "http://127.0.0.1:${server.address.port}/api/openapi")
            val key = cimeSessionKey(api.createSession("test-token"))
            assertEquals("a+b/c", key)
            api.subscribe("test-token", key)
            assertEquals(
                listOf("GET", "/api/openapi/open/v1/sessions/auth", "Bearer test-token"),
                requests.remove(),
            )
            assertEquals(
                listOf("POST", "/api/openapi/open/v1/sessions/events/subscribe/donation?sessionKey=a%2Bb%2Fc", "Bearer test-token"),
                requests.remove(),
            )
            val error = assertThrows(DonationException::class.java) { api.createSession("rejected-secret") }
            assertEquals(401, error.statusCode)
            assertFalse(error.toString().contains("rejected-secret"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `OAuth authorization links encode the redirect and reject mismatched state`() {
        val redirect = URI.create("https://example.invalid/callback?plugin=creatorcore")
        val chzzk = DonationOAuth(DonationPlatform.CHZZK, "test-client", "test-secret")
        val cime = DonationOAuth(DonationPlatform.CIME, "test-client", "test-secret")
        assertEquals("chzzk.naver.com", chzzk.authorizationUri(redirect, "a+b").host)
        assertEquals("/auth/openapi/account-interlock", cime.authorizationUri(redirect, "a+b").path)
        assertEquals("clientId=test-client&redirectUri=https%3A%2F%2Fexample.invalid%2Fcallback%3Fplugin%3Dcreatorcore&state=a%2Bb",
            cime.authorizationUri(redirect, "a+b").rawQuery)
        assertThrows(IllegalArgumentException::class.java) { cime.exchange("code", "expected", "wrong") }
    }
}
