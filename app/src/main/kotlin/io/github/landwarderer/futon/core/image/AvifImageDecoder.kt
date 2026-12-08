package io.github.landwarderer.futon.core.image

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.request.maxBitmapSize
import coil3.util.component1
import coil3.util.component2
import com.davemorrissey.labs.subscaleview.decoder.ImageDecodeException
import kotlinx.coroutines.runInterruptible
import org.aomedia.avif.android.AvifDecoder
import io.github.landwarderer.futon.core.util.ext.readByteBuffer

class AvifImageDecoder(
	private val source: ImageSource,
	private val options: Options,
) : Decoder {

	override suspend fun decode(): DecodeResult = runInterruptible {
		val bytes = source.source().readByteBuffer()
		val decoder = AvifDecoder.create(bytes) ?: throw ImageDecodeException(
			uri = source.fileOrNull()?.toString(),
			format = "avif",
			message = "Requested to decode byte buffer which cannot be handled by AvifDecoder",
		)
		try {
			val config = if (decoder.depth == 8 || decoder.alphaPresent) {
				Bitmap.Config.ARGB_8888
			} else {
				Bitmap.Config.RGB_565
			}
			val bitmap = createBitmap(decoder.width, decoder.height, config)
			val result = decoder.nextFrame(bitmap)
			if (result != 0) {
				bitmap.recycle()
				throw ImageDecodeException(
					uri = source.fileOrNull()?.toString(),
					format = "avif",
					message = AvifDecoder.resultToString(result),
				)
			}
			// downscaling
			val (dstWidth, dstHeight) = DecodeUtils.computeDstSize(
				srcWidth = bitmap.width,
				srcHeight = bitmap.height,
				targetSize = options.size,
				scale = options.scale,
				maxSize = options.maxBitmapSize,
			)
			if (dstWidth < bitmap.width || dstHeight < bitmap.height) {
				val scaled = bitmap.scale(dstWidth, dstHeight)
				bitmap.recycle()
				DecodeResult(
					image = scaled.asImage(),
					isSampled = true,
				)
			} else {
				DecodeResult(
					image = bitmap.asImage(),
					isSampled = false,
				)
			}
		} finally {
			decoder.release()
		}
	}

	class Factory : Decoder.Factory {

		override fun create(
			result: SourceFetchResult,
			options: Options,
			imageLoader: ImageLoader
		): Decoder? = if (isApplicable(result)) {
			AvifImageDecoder(result.source, options)
		} else {
			null
		}

		override fun equals(other: Any?) = other is Factory

		override fun hashCode() = javaClass.hashCode()

		private fun isApplicable(result: SourceFetchResult): Boolean {
			if (result.mimeType.equals("image/avif", ignoreCase = true)) {
				return true
			}
			return runCatching {
				val peek = result.source.source().peek()
				if (!peek.request(12)) return false
				val header = peek.buffer.copy().readByteArray(12)
				header[4] == 'f'.code.toByte() &&
					header[5] == 't'.code.toByte() &&
					header[6] == 'y'.code.toByte() &&
					header[7] == 'p'.code.toByte() && (
					(header[8] == 'a'.code.toByte() && header[9] == 'v'.code.toByte() && header[10] == 'i'.code.toByte() && (header[11] == 'f'.code.toByte() || header[11] == 's'.code.toByte())) ||
						(header[8] == 'm'.code.toByte() && header[9] == 'i'.code.toByte() && header[10] == 'f'.code.toByte() && header[11] == '1'.code.toByte())
					)
			}.getOrDefault(false)
		}
	}
}
