package com.example.webhookprocessor.security

import jakarta.servlet.FilterChain
import jakarta.servlet.ReadListener
import jakarta.servlet.ServletInputStream
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import jakarta.servlet.http.HttpServletResponse
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.util.StreamUtils
import org.springframework.web.filter.OncePerRequestFilter
import java.io.ByteArrayInputStream

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestCachingFilter : OncePerRequestFilter() {

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val path = request.requestURI
        val isJson = request.contentType?.contains("application/json", ignoreCase = true) ?: false

        if (path.startsWith("/webhooks") && request.method.equals("POST", ignoreCase = true) && isJson) {
            val wrappedRequest = CachedBodyHttpServletRequest(request)
            filterChain.doFilter(wrappedRequest, response)
        } else {
            filterChain.doFilter(request, response)
        }
    }

    private class CachedBodyHttpServletRequest(request: HttpServletRequest) : HttpServletRequestWrapper(request) {
        private val cachedBody: ByteArray = StreamUtils.copyToByteArray(request.inputStream)

        override fun getInputStream(): ServletInputStream {
            return CachedBodyServletInputStream(cachedBody)
        }
    }

    private class CachedBodyServletInputStream(private val cachedBody: ByteArray) : ServletInputStream() {
        private val inputStream = ByteArrayInputStream(cachedBody)
        override fun isFinished(): Boolean = inputStream.available() == 0
        override fun isReady(): Boolean = true
        override fun setReadListener(readListener: ReadListener) {}
        override fun read(): Int = inputStream.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = inputStream.read(b, off, len)
    }
}
