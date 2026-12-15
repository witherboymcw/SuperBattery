package com.witherboymcw.superbattery.awareness

import android.graphics.RectF
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.card.MaterialCardView
import com.google.android.material.shape.ShapeAppearanceModel
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.mockito.Mockito
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class CornerAwarenessTest {
    private fun createMockCard(): MaterialCardView = mock {
        on { shapeAppearanceModel } doReturn ShapeAppearanceModel.builder().build()
    }

    private fun capturedShape(card: MaterialCardView): ShapeAppearanceModel {
        val captor = argumentCaptor<ShapeAppearanceModel>()
        verify(card).shapeAppearanceModel = captor.capture()
        return captor.lastValue
    }

    @Test
    fun testCornerAwarenessHelperDynamicRadiusCalculation() {
        val density = 2.0f
        assertEquals(24f, CornerAwareness.calculateDynamicCornerRadius(null, density), 0.001f)
    }

    @Test
    fun preAndroid12UsesDefaultWithoutReadingPlatformCorners() {
        // AndroidX initializes CONSUMED via a platform builder unavailable in local JVM tests.
        val insets: WindowInsetsCompat = Mockito.mockConstruction(WindowInsetsCompat.Builder::class.java) { builder, _ ->
            whenever(builder.build()).thenReturn(WindowInsetsCompat(null))
        }.use { mock() }
        assertEquals(24f, CornerAwareness.calculateDynamicCornerRadius(insets, 2f), 0.001f)
        verifyNoInteractions(insets)
    }

    @Test
    fun testMiniSquareTopEdgeTouchRotatedWindowMetrics() {
        // Max bounds in portrait orientation (0, 0, 1080, 2400)
        val maxL = 0
        val maxT = 0
        val maxR = 1080
        val maxB = 2400

        // 1. Top half window in portrait: currentTop = 0 -> touches top edge of screen
        val topHalfPortrait = CornerAwareness.checkWindowScreenTouches(
            currentLeft = 0, currentTop = 0, currentRight = 1080, currentBottom = 1200,
            maxLeft = maxL, maxTop = maxT, maxRight = maxR, maxBottom = maxB
        )
        assertTrue(topHalfPortrait.touchesTopEdge)

        // 2. Bottom half window in portrait: currentTop = 1200 > 0 -> does NOT touch top edge of screen
        val bottomHalfPortrait = CornerAwareness.checkWindowScreenTouches(
            currentLeft = 0, currentTop = 1200, currentRight = 1080, currentBottom = 2400,
            maxLeft = maxL, maxTop = maxT, maxRight = maxR, maxBottom = maxB
        )
        assertFalse(bottomHalfPortrait.touchesTopEdge)

        // Max bounds in landscape orientation (0, 0, 2400, 1080) - WindowMetrics rotates coordinate space
        val landMaxL = 0
        val landMaxT = 0
        val landMaxR = 2400
        val landMaxB = 1080

        // 3. Left half window in landscape: currentTop = 0 -> touches physical top edge of display
        val leftHalfLandscape = CornerAwareness.checkWindowScreenTouches(
            currentLeft = 0, currentTop = 0, currentRight = 1200, currentBottom = 1080,
            maxLeft = landMaxL, maxTop = landMaxT, maxRight = landMaxR, maxBottom = landMaxB
        )
        assertTrue(leftHalfLandscape.touchesTopEdge)

        // 4. Right half window in landscape: currentTop = 0 -> also touches physical top edge of display
        val rightHalfLandscape = CornerAwareness.checkWindowScreenTouches(
            currentLeft = 1200, currentTop = 0, currentRight = 2400, currentBottom = 1080,
            maxLeft = landMaxL, maxTop = landMaxT, maxRight = landMaxR, maxBottom = landMaxB
        )
        assertTrue(rightHalfLandscape.touchesTopEdge)
    }

    @Test
    fun testMiniSquareCornerTouchesGeometry() {
        // Max bounds portrait (0, 0, 1080, 2400)
        // 1. Nửa dưới màn hình dọc (Bottom half portrait split-screen: 0, 1200, 1080, 2400)
        val touches1 = CornerAwareness.checkWindowScreenTouches(
            currentLeft = 0, currentTop = 1200, currentRight = 1080, currentBottom = 2400,
            maxLeft = 0, maxTop = 0, maxRight = 1080, maxBottom = 2400
        )
        assertTrue(touches1.touchesBottomLeft)
        assertTrue(touches1.touchesBottomRight)
        assertFalse(touches1.touchesTop)

        // 2. Nửa trên màn hình dọc (Top half portrait split-screen: 0, 0, 1080, 1200)
        val touches2 = CornerAwareness.checkWindowScreenTouches(
            currentLeft = 0, currentTop = 0, currentRight = 1080, currentBottom = 1200,
            maxLeft = 0, maxTop = 0, maxRight = 1080, maxBottom = 2400
        )
        assertFalse(touches2.touchesBottomLeft)
        assertFalse(touches2.touchesBottomRight)
        assertTrue(touches2.touchesTop)

        // Max bounds landscape (0, 0, 2400, 1080)
        // 3. Nửa trái màn hình ngang (Left half landscape split-screen: 0, 0, 1200, 1080)
        val touches3 = CornerAwareness.checkWindowScreenTouches(
            currentLeft = 0, currentTop = 0, currentRight = 1200, currentBottom = 1080,
            maxLeft = 0, maxTop = 0, maxRight = 2400, maxBottom = 1080
        )
        assertTrue(touches3.touchesBottomLeft)
        assertFalse(touches3.touchesBottomRight)
        assertTrue(touches3.touchesTop)

        // 4. Nửa phải màn hình ngang (Right half landscape split-screen: 1200, 0, 2400, 1080)
        val touches4 = CornerAwareness.checkWindowScreenTouches(
            currentLeft = 1200, currentTop = 0, currentRight = 2400, currentBottom = 1080,
            maxLeft = 0, maxTop = 0, maxRight = 2400, maxBottom = 1080
        )
        assertFalse(touches4.touchesBottomLeft)
        assertTrue(touches4.touchesBottomRight)
        assertTrue(touches4.touchesTop)
    }

    @Test
    fun testMiniSquareAsymmetricCornersApplication() {
        val density = 2.0f
        val defaultRadiusPx = 24f // 12 dp at density 2
        val expectedDynamicRadiusPx = 68f // 100 px minus 16 dp at density 2

        val dynamicRadius = CornerAwareness.radiusForScreenCorner(100, density)
        assertEquals(expectedDynamicRadiusPx, dynamicRadius, 0.001f)
        assertEquals(defaultRadiusPx, CornerAwareness.radiusForScreenCorner(30, density), 0.001f)

        // Scenario 1: Mini Square Mode - Nửa dưới màn hình dọc (touchesBottomLeft = true, touchesBottomRight = true)
        val cardTemp1 = createMockCard()
        val cardGraph1 = createMockCard()

        CornerAwareness.applyAsymmetricCornersToCards(
            cardBattery = createMockCard(),
            cardNetwork = createMockCard(),
            cardVoltage = createMockCard(),
            cardRam = createMockCard(),
            cardTemp = cardTemp1,
            dynamicRadiusPx = dynamicRadius,
            density = density,
            isPortrait = true,
            isMiniSquare = true,
            touchesBottomLeft = true,
            touchesBottomRight = true,
            cardMiniSquareGraph = cardGraph1
        )

        val tempModel1 = capturedShape(cardTemp1)
        assertEquals(defaultRadiusPx, tempModel1.topLeftCornerSize.getCornerSize(RectF()), 0.001f)
        assertEquals(defaultRadiusPx, tempModel1.topRightCornerSize.getCornerSize(RectF()), 0.001f)
        assertEquals(defaultRadiusPx, tempModel1.bottomRightCornerSize.getCornerSize(RectF()), 0.001f)
        assertEquals(expectedDynamicRadiusPx, tempModel1.bottomLeftCornerSize.getCornerSize(RectF()), 0.001f)
        assertTrue(tempModel1.bottomLeftCornerSize.getCornerSize(RectF()) > defaultRadiusPx)

        val graphModel1 = capturedShape(cardGraph1)
        assertEquals(defaultRadiusPx, graphModel1.topLeftCornerSize.getCornerSize(RectF()), 0.001f)
        assertEquals(defaultRadiusPx, graphModel1.topRightCornerSize.getCornerSize(RectF()), 0.001f)
        assertEquals(defaultRadiusPx, graphModel1.bottomLeftCornerSize.getCornerSize(RectF()), 0.001f)
        assertEquals(expectedDynamicRadiusPx, graphModel1.bottomRightCornerSize.getCornerSize(RectF()), 0.001f)
        assertTrue(graphModel1.bottomRightCornerSize.getCornerSize(RectF()) > defaultRadiusPx)

        // Scenario 2: Mini Square Mode - Nửa trên màn hình dọc (touchesBottomLeft = false, touchesBottomRight = false)
        val cardTemp2 = createMockCard()
        val cardGraph2 = createMockCard()

        CornerAwareness.applyAsymmetricCornersToCards(
            cardBattery = createMockCard(),
            cardNetwork = createMockCard(),
            cardVoltage = createMockCard(),
            cardRam = createMockCard(),
            cardTemp = cardTemp2,
            dynamicRadiusPx = dynamicRadius,
            density = density,
            isPortrait = true,
            isMiniSquare = true,
            touchesBottomLeft = false,
            touchesBottomRight = false,
            cardMiniSquareGraph = cardGraph2
        )

        assertEquals(defaultRadiusPx, capturedShape(cardTemp2).bottomLeftCornerSize.getCornerSize(RectF()), 0.001f)

        assertEquals(defaultRadiusPx, capturedShape(cardGraph2).bottomRightCornerSize.getCornerSize(RectF()), 0.001f)

        // Scenario 3: Mini Square Mode - Nửa trái màn hình ngang (touchesBottomLeft = true, touchesBottomRight = false)
        val cardTemp3 = createMockCard()
        val cardGraph3 = createMockCard()

        CornerAwareness.applyAsymmetricCornersToCards(
            cardBattery = createMockCard(),
            cardNetwork = createMockCard(),
            cardVoltage = createMockCard(),
            cardRam = createMockCard(),
            cardTemp = cardTemp3,
            dynamicRadiusPx = dynamicRadius,
            density = density,
            isPortrait = false,
            isMiniSquare = true,
            touchesBottomLeft = true,
            touchesBottomRight = false,
            cardMiniSquareGraph = cardGraph3
        )

        assertEquals(expectedDynamicRadiusPx, capturedShape(cardTemp3).bottomLeftCornerSize.getCornerSize(RectF()), 0.001f)

        assertEquals(defaultRadiusPx, capturedShape(cardGraph3).bottomRightCornerSize.getCornerSize(RectF()), 0.001f)

        // Scenario 4: Mini Square Mode - Nửa phải màn hình ngang (touchesBottomLeft = false, touchesBottomRight = true)
        val cardTemp4 = createMockCard()
        val cardGraph4 = createMockCard()

        CornerAwareness.applyAsymmetricCornersToCards(
            cardBattery = createMockCard(),
            cardNetwork = createMockCard(),
            cardVoltage = createMockCard(),
            cardRam = createMockCard(),
            cardTemp = cardTemp4,
            dynamicRadiusPx = dynamicRadius,
            density = density,
            isPortrait = false,
            isMiniSquare = true,
            touchesBottomLeft = false,
            touchesBottomRight = true,
            cardMiniSquareGraph = cardGraph4
        )

        assertEquals(defaultRadiusPx, capturedShape(cardTemp4).bottomLeftCornerSize.getCornerSize(RectF()), 0.001f)

        assertEquals(expectedDynamicRadiusPx, capturedShape(cardGraph4).bottomRightCornerSize.getCornerSize(RectF()), 0.001f)
    }

    @Test
    fun testNonMiniSquareAsymmetricCornersCompatibility() {
        val density = 2.0f
        val defaultRadiusPx = 24f // 12 dp at density 2

        // Standard Portrait mode
        val cardTempP = createMockCard()

        CornerAwareness.applyAsymmetricCornersToCards(
            cardBattery = createMockCard(),
            cardNetwork = createMockCard(),
            cardVoltage = createMockCard(),
            cardRam = createMockCard(),
            cardTemp = cardTempP,
            dynamicRadiusPx = defaultRadiusPx,
            density = density,
            isPortrait = true,
            isMiniSquare = false
        )

        val tempModelP = capturedShape(cardTempP)
        assertEquals(defaultRadiusPx, tempModelP.bottomLeftCornerSize.getCornerSize(RectF()), 0.001f)
        assertEquals(defaultRadiusPx, tempModelP.bottomRightCornerSize.getCornerSize(RectF()), 0.001f)

        // Standard Landscape mode
        val cardVoltageL = createMockCard()
        val cardRamL = createMockCard()

        CornerAwareness.applyAsymmetricCornersToCards(
            cardBattery = createMockCard(),
            cardNetwork = createMockCard(),
            cardVoltage = cardVoltageL,
            cardRam = cardRamL,
            cardTemp = createMockCard(),
            dynamicRadiusPx = defaultRadiusPx,
            density = density,
            isPortrait = false,
            isMiniSquare = false
        )

        assertEquals(defaultRadiusPx, capturedShape(cardVoltageL).bottomLeftCornerSize.getCornerSize(RectF()), 0.001f)

        assertEquals(defaultRadiusPx, capturedShape(cardRamL).topRightCornerSize.getCornerSize(RectF()), 0.001f)
    }
}
