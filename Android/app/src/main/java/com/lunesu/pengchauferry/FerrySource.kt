package com.lunesu.pengchauferry

import org.jsoup.HttpStatusException
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.security.MessageDigest

internal data class FerrySource(val etag: String?, val lastModified: String?, val digest: String)
internal data class FetchedFerrySource(val source: FerrySource, val document: Document?)

internal fun fetchFerrySource(url: String, previous: FerrySource?): FetchedFerrySource? {
    val request = Jsoup.connect(url).timeout(5000).ignoreHttpErrors(true)
    previous?.etag?.let { request.header("If-None-Match", it) }
    previous?.lastModified?.let { request.header("If-Modified-Since", it) }
    val response = request.execute()
    if (response.statusCode() == 304 && previous != null) return null
    if (response.statusCode() != 200) throw HttpStatusException(response.statusMessage(), response.statusCode(), url)

    val digest = MessageDigest.getInstance("SHA-256").digest(response.bodyAsBytes())
        .joinToString("") { "%02x".format(it) }
    val source = FerrySource(response.header("ETag"), response.header("Last-Modified"), digest)
    return FetchedFerrySource(source, if (digest == previous?.digest) null else response.parse())
}
