package io.github.landwarderer.futon.core.network

import okhttp3.Dns
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Lock-free TTL DNS cache that eliminates redundant DNS / DoH round-trips across
 * parallel global search queries and rapid manga page prefetch bursts.
 */
class CachingDns(
	private val delegateProvider: () -> Dns,
	private val ttlMillis: Long = DEFAULT_TTL_MS,
	private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
	private val clockMillis: () -> Long = System::currentTimeMillis,
) : Dns {

	private data class CacheEntry(
		val addresses: List<InetAddress>,
		val expiresAtMillis: Long,
	)

	private val cache = ConcurrentHashMap<String, CacheEntry>()

	override fun lookup(hostname: String): List<InetAddress> {
		val key = hostname.lowercase()
		val now = clockMillis()
		val cached = cache[key]
		if (cached != null && now < cached.expiresAtMillis) {
			return cached.addresses
		}

		val resolved = delegateProvider().lookup(hostname)
		if (resolved.isNotEmpty()) {
			if (cache.size >= maxEntries) {
				evictExpiredOrTrim(now)
			}
			cache[key] = CacheEntry(
				addresses = resolved,
				expiresAtMillis = now + ttlMillis,
			)
		}
		return resolved
	}

	fun invalidate() {
		cache.clear()
	}

	fun size(): Int = cache.size

	private fun evictExpiredOrTrim(now: Long) {
		val iterator = cache.entries.iterator()
		while (iterator.hasNext()) {
			if (now >= iterator.next().value.expiresAtMillis) {
				iterator.remove()
			}
		}
		if (cache.size >= maxEntries) {
			cache.clear()
		}
	}

	companion object {
		val DEFAULT_TTL_MS: Long = TimeUnit.MINUTES.toMillis(5)
		const val DEFAULT_MAX_ENTRIES = 512
	}
}
