package io.github.landwarderer.futon.core.util

class AlphanumComparator : Comparator<String> {

	override fun compare(s1: String?, s2: String?): Int {
		if (s1 == null || s2 == null) {
			return 0
		}
		val len1 = s1.length
		val len2 = s2.length
		var i1 = 0
		var i2 = 0
		while (i1 < len1 && i2 < len2) {
			val c1 = s1[i1]
			val c2 = s2[i2]
			if (c1.isDigit() && c2.isDigit()) {
				val end1 = scanDigitsEnd(s1, len1, i1)
				val end2 = scanDigitsEnd(s2, len2, i2)
				val chunkLen1 = end1 - i1
				val chunkLen2 = end2 - i2
				if (chunkLen1 != chunkLen2) {
					return chunkLen1 - chunkLen2
				}
				var k = 0
				while (k < chunkLen1) {
					val diff = s1[i1 + k] - s2[i2 + k]
					if (diff != 0) return diff
					k++
				}
				i1 = end1
				i2 = end2
			} else {
				val diff = c1 - c2
				if (diff != 0) return diff
				i1++
				i2++
			}
		}
		return len1 - len2
	}

	private fun scanDigitsEnd(s: String, len: Int, start: Int): Int {
		var i = start + 1
		while (i < len && s[i].isDigit()) {
			i++
		}
		return i
	}
}
