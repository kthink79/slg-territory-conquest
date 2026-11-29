package com.game.slg.ui

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 영웅 초상화 로더 — v0.12.0
 *
 * 사용자 요청(2026-11-29):
 *  *"303명 영웅 초상화를 원본 540×810 대신 표시 크기 맞춤 축소 디코드(inSampleSize + LruCache)로
 *   로더를 교체해 메모리·스크롤을 최적화해줘."*
 *
 * 기존에는 `painterResource()` 로 원본(540×810, ARGB 1.75MB)을 그대로 디코드해
 * 34~96dp 카드에 그렸다. 카드 한 장이 실제로는 100KB 남짓이면 되는 자리에
 * 1.7MB 를 잡고 있어, 명부를 훑을 때 메모리와 GC 가 크게 흔들렸다.
 *
 * 지금은
 *  · 표시 크기(px)에 맞는 2의 거듭제곱 `inSampleSize` 를 골라 디코드하고,
 *  · 같은 리소스·같은 배율의 결과를 [LruCache] (기본 12MB) 에 담아 재사용한다.
 *  · 캐시가 넘치면 가장 오래 쓴 항목부터 버려 303명을 다 훑어도 힙이 무너지지 않는다.
 *
 * 배율 계산 [PortraitDecode.sampleSize] 는 순수 함수라 JVM 단위 테스트로 검증한다.
 */
object PortraitDecode {

    /** 표시 크기에 맞는 2의 거듭제곱 배율 — 원본/2^n 이 표시 크기보다 작아지지 않는 최대 n */
    fun sampleSize(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): Int {
        if (sourceWidth <= 0 || sourceHeight <= 0) return 1
        if (targetWidth <= 0 || targetHeight <= 0) return 1
        var sample = 1
        while (sourceWidth / (sample * 2) >= targetWidth &&
            sourceHeight / (sample * 2) >= targetHeight
        ) {
            sample *= 2
        }
        return sample
    }

    /** 배율을 적용한 디코드 크기 — "270×405" 처럼 화면·로그에 보인다 */
    fun decodedSize(sourceWidth: Int, sourceHeight: Int, sampleSize: Int): Pair<Int, Int> {
        val sample = sampleSize.coerceAtLeast(1)
        return (sourceWidth / sample).coerceAtLeast(1) to (sourceHeight / sample).coerceAtLeast(1)
    }

    /** 배율 적용 시 실제로 잡는 바이트 (ARGB_8888 = 4바이트/px) */
    fun decodedBytes(sourceWidth: Int, sourceHeight: Int, sampleSize: Int): Int {
        val (w, h) = decodedSize(sourceWidth, sourceHeight, sampleSize)
        return w * h * 4
    }

    /** 캐시 키 — 같은 리소스를 같은 배율로 디코드한 결과만 재사용한다 */
    fun cacheKey(resId: Int, sampleSize: Int): String = "$resId@$sampleSize"
}

/** 초상화 캐시 — 화면 회전·탭 이동에도 살아 있도록 프로세스 전역으로 둔다 */
object HeroPortraitCache {

    /** 캐시 상한 (바이트) — 대략 100KB 짜리 축소본 120장 분 */
    const val MAX_BYTES: Int = 12 * 1024 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    /** 표시 크기에 맞춰 디코드하고 캐시에 담는다 — 실패하면 null(호출 쪽이 리소스로 대체) */
    fun load(resources: Resources, resId: Int, targetWidth: Int, targetHeight: Int): ImageBitmap? {
        // 원본 크기만 먼저 읽어 배율을 정한다(픽셀은 아직 잡지 않는다)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, resId, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = PortraitDecode.sampleSize(
            sourceWidth = bounds.outWidth,
            sourceHeight = bounds.outHeight,
            targetWidth = targetWidth,
            targetHeight = targetHeight
        )
        val key = PortraitDecode.cacheKey(resId, sample)
        cache.get(key)?.let { return it }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }
        val bitmap = try {
            BitmapFactory.decodeResource(resources, resId, options)
        } catch (_: OutOfMemoryError) {
            null
        } ?: return null
        val image = bitmap.asImageBitmap()
        cache.put(key, image)
        return image
    }

    /** 테스트·진단용 — 지금 캐시가 들고 있는 바이트 */
    fun sizeBytes(): Int = cache.size()

    fun clear() = cache.evictAll()
}

/**
 * 초상화를 표시 크기에 맞춰 디코드해 돌려준다.
 * 컴포저블 밖(테스트)에서는 [HeroPortraitCache.load] 를 직접 쓴다.
 */
@Composable
fun rememberHeroPortrait(resId: Int, widthDp: Int): ImageBitmap? {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetWidth = with(density) { widthDp.dp.roundToPx() }.coerceAtLeast(1)
    val targetHeight = (targetWidth * 3) / 2
    return remember(resId, targetWidth, targetHeight) {
        HeroPortraitCache.load(context.resources, resId, targetWidth, targetHeight)
    }
}
