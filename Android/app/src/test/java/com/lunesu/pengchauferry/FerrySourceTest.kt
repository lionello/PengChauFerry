package com.lunesu.pengchauferry

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FerrySourceTest {
    @Test
    fun reusesValidatorsAndSkipsUnchangedBodies() {
        val lastModified = "Mon, 20 Apr 2026 07:48:44 GMT"
        val initialTag = "W/\"schedule-1\""
        val newTag = "\"schedule-2\""
        MockWebServer().use { server ->
            server.enqueue(page("Original", initialTag, lastModified))
            server.enqueue(MockResponse().setResponseCode(304))
            server.enqueue(page("Original", newTag, lastModified))
            server.enqueue(page("Updated", newTag, lastModified))
            val url = server.url("/schedule").toString()

            val first = fetchFerrySource(url, null)!!
            assertEquals("<title>Original</title>", first.body?.toString(Charsets.UTF_8))
            assertNull(server.takeRequest().getHeader("If-None-Match"))

            assertNull(fetchFerrySource(url, first.source))
            val conditional = server.takeRequest()
            assertEquals(initialTag, conditional.getHeader("If-None-Match"))
            assertEquals(lastModified, conditional.getHeader("If-Modified-Since"))

            val identical = fetchFerrySource(url, first.source)!!
            assertNull(identical.body)
            assertEquals(newTag, identical.source.etag)
            assertEquals("<title>Updated</title>", fetchFerrySource(url, identical.source)?.body?.toString(Charsets.UTF_8))
        }
    }

    private fun page(title: String, etag: String, lastModified: String): MockResponse =
        MockResponse()
            .setHeader("Content-Type", "text/html; charset=utf-8")
            .setHeader("ETag", etag)
            .setHeader("Last-Modified", lastModified)
            .setBody("<title>$title</title>")
}
