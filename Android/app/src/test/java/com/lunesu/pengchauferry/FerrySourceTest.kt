package com.lunesu.pengchauferry

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetSocketAddress

class FerrySourceTest {
    @Test
    fun reusesValidatorsAndSkipsUnchangedBodies() {
        val lastModified = "Mon, 20 Apr 2026 07:48:44 GMT"
        val initialTag = "W/\"schedule-1\""
        val newTag = "\"schedule-2\""
        var calls = 0
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/schedule") { exchange ->
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.responseHeaders.add("Last-Modified", lastModified)
            when (++calls) {
                1 -> exchange.responseHeaders.add("ETag", initialTag)
                2 -> {
                    if (exchange.requestHeaders.getFirst("If-None-Match") == initialTag &&
                        exchange.requestHeaders.getFirst("If-Modified-Since") == lastModified) {
                        exchange.sendResponseHeaders(304, -1)
                        exchange.close()
                        return@createContext
                    }
                }
                else -> exchange.responseHeaders.add("ETag", newTag)
            }
            val title = if (calls < 4) "Original" else "Updated"
            val bytes = "<title>$title</title>".toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/schedule"
            val first = fetchFerrySource(url, null)!!
            assertEquals("Original", first.document?.title())
            assertNull(fetchFerrySource(url, first.source))
            val identical = fetchFerrySource(url, first.source)!!
            assertNull(identical.document)
            assertEquals(newTag, identical.source.etag)
            assertEquals("Updated", fetchFerrySource(url, identical.source)?.document?.title())
        } finally {
            server.stop(0)
        }
    }
}
