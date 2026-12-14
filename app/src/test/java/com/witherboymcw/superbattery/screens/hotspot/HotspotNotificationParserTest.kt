package com.witherboymcw.superbattery.screens.hotspot

import com.witherboymcw.superbattery.screens.hotspot.HotspotNotificationListener.Companion.HotspotState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HotspotNotificationParserTest {

    @Test
    fun testParseEnglishNotifications_OnEmpty() {
        val result1 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Mobile Hotspot",
            notificationContent = "No devices connected"
        )
        assertEquals(HotspotState.OnEmpty, result1)

        val result2 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Portable Hotspot active",
            notificationContent = "0 connected devices"
        )
        assertEquals(HotspotState.OnEmpty, result2)
    }

    @Test
    fun testParseEnglishNotifications_OnConnected() {
        val result1 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Tethering or Mobile Hotspot",
            notificationContent = "3 devices connected"
        )
        val expectedState = HotspotState.OnConnected(3)
        assertEquals(expectedState, result1)

        val result2 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Personal Hotspot",
            notificationContent = "1 client connected"
        )
        val expectedState2 = HotspotState.OnConnected(1)
        assertEquals(expectedState2, result2)
    }

    @Test
    fun testParseVietnameseNotifications_OnEmpty() {
        val result1 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Điểm phát sóng wifi cá nhân",
            notificationContent = "Không có thiết bị nào kết nối"
        )
        assertEquals(HotspotState.OnEmpty, result1)

        val result2 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Phát sóng Wifi & Chia sẻ mạng",
            notificationContent = "Chưa có thiết bị kết nối"
        )
        assertEquals(HotspotState.OnEmpty, result2)

        // Screenshot 1: Wi-Fi sharing turned on, no device count
        val resultImage1 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Đã bật Chia sẻ Wi-Fi",
            notificationContent = "Nhấn để thiết lập."
        )
        assertEquals(HotspotState.OnEmpty, resultImage1)

        // Screenshot 3: Hotspot / network sharing activated, no devices connected
        val resultImage3 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Kích hoạt chia sẻ mạng hoặc điểm phát sóng",
            notificationContent = "Không có thiết bị nào được kết nối"
        )
        assertEquals(HotspotState.OnEmpty, resultImage3)
    }

    @Test
    fun testParseVietnameseNotifications_OnConnected() {
        val result1 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Điểm truy cập cá nhân & chia sẻ mạng",
            notificationContent = "2 thiết bị đã kết nối"
        )
        val expectedState = HotspotState.OnConnected(2)
        assertEquals(expectedState, result1)

        val result2 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Chia sẻ kết nối Internet (Hotspot)",
            notificationContent = "5 thiết bị kết nối"
        )
        val expectedState2 = HotspotState.OnConnected(5)
        assertEquals(expectedState2, result2)

        // Screenshot 2: 1 device connected via Wi-Fi sharing
        val resultImage2 = HotspotNotificationParser.parseNotification(
            notificationTitle = "1 thiết bị được kết nối qua Chia sẻ Wi-Fi.",
            notificationContent = "Nhấn để thiết lập."
        )
        val expectedState3 = HotspotState.OnConnected(1)
        assertEquals(expectedState3, resultImage2)
    }

    @Test
    fun testParseNonHotspotNotification() {
        val result1 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Cập nhật ứng dụng",
            notificationContent = "Tải xuống hoàn tất"
        )
        assertNull(result1)

        // General sharing notifications without hotspot/wifi/network/internet/tether/etc. keywords
        val result2 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Đã bật chia sẻ vị trí",
            notificationContent = "Không có thiết bị nào kết nối"
        )
        assertNull(result2)

        val result3 = HotspotNotificationParser.parseNotification(
            notificationTitle = "Chia sẻ tệp qua Bluetooth",
            notificationContent = "1 tệp đã nhận"
        )
        assertNull(result3)
    }
}
