package io.github.landwarderer.futon.core.network

import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicInteger

class CachingDnsTest {

	@Test
	fun cachesRepeatedLookupsCaseInsensitivelyUntilTtlExpires() {
		var now = 1_000L
		val calls = AtomicInteger(0)
		val addr = InetAddress.getByAddress("example.com", byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
		val delegate = Dns {
			calls.incrementAndGet()
			listOf(addr)
		}
		val dns = CachingDns(
			delegateProvider = { delegate },
			ttlMillis = 60_000L,
			clockMillis = { now },
		)

		assertEquals(listOf(addr), dns.lookup("Example.COM"))
		assertEquals(listOf(addr), dns.lookup("example.com"))
		assertEquals(1, calls.get())

		// Advance past TTL -> triggers fresh lookup
		now += 60_001L
		assertEquals(listOf(addr), dns.lookup("example.com"))
		assertEquals(2, calls.get())
	}

	@Test
	fun invalidateForcesFreshLookup() {
		val calls = AtomicInteger(0)
		val addr = InetAddress.getByAddress("cdn.test", byteArrayOf(1, 1, 1, 1))
		val dns = CachingDns(
			delegateProvider = {
				Dns {
					calls.incrementAndGet()
					listOf(addr)
				}
			},
			ttlMillis = 300_000L,
		)

		dns.lookup("cdn.test")
		dns.lookup("cdn.test")
		assertEquals(1, calls.get())

		dns.invalidate()
		dns.lookup("cdn.test")
		assertEquals(2, calls.get())
	}
}
