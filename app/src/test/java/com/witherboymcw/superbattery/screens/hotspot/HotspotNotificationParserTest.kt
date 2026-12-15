package com.witherboymcw.superbattery.screens.hotspot

import com.witherboymcw.superbattery.screens.hotspot.HotspotNotificationListener.Companion.HotspotState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HotspotNotificationParserTest {

    @Test
    fun testParseEnglishNotifications_OnEmpty() {
        assertEquals(
            HotspotState.OnEmpty,
            HotspotNotificationParser.parseNotification(
                notificationTitle = "Mobile Hotspot",
                notificationContent = "No devices connected"
            )
        )

        assertEquals(
            HotspotState.OnEmpty,
            HotspotNotificationParser.parseNotification(
                notificationTitle = "Portable Hotspot active",
                notificationContent = "0 connected devices"
            )
        )
    }

    @Test
    fun testParseEnglishNotifications_OnConnected() {
        assertEquals(
            3,
            (HotspotNotificationParser.parseNotification(
                notificationTitle = "Tethering or Mobile Hotspot",
                notificationContent = "3 devices connected",
            ) as? HotspotState.OnConnected)?.clients,
        )

        assertEquals(
            1,
            (HotspotNotificationParser.parseNotification(
                notificationTitle = "Personal Hotspot",
                notificationContent = "1 client connected",
            ) as? HotspotState.OnConnected)?.clients,
        )
    }

    @Test
    fun testParseVietnameseNotifications_OnEmpty() {
        assertEquals(
            HotspotState.OnEmpty,
            HotspotNotificationParser.parseNotification(
                notificationTitle = "Điểm phát sóng wifi cá nhân",
                notificationContent = "Không có thiết bị nào kết nối"
            )
        )

        assertEquals(
            HotspotState.OnEmpty,
            HotspotNotificationParser.parseNotification(
                notificationTitle = "Phát sóng Wifi & Chia sẻ mạng",
                notificationContent = "Chưa có thiết bị kết nối"
            )
        )

        // Screenshot 1: Wi-Fi sharing turned on, no device count
        assertEquals(
            HotspotState.OnEmpty,
            HotspotNotificationParser.parseNotification(
                notificationTitle = "Đã bật Chia sẻ Wi-Fi",
                notificationContent = "Nhấn để thiết lập."
            )
        )

        // Screenshot 3: Hotspot / network sharing activated, no devices connected
        assertEquals(
            HotspotState.OnEmpty,
            HotspotNotificationParser.parseNotification(
                notificationTitle = "Kích hoạt chia sẻ mạng hoặc điểm phát sóng",
                notificationContent = "Không có thiết bị nào được kết nối"
            )
        )
    }

    @Test
    fun testParseVietnameseNotifications_OnConnected() {
        assertEquals(
            2,
            (HotspotNotificationParser.parseNotification(
                notificationTitle = "Điểm truy cập cá nhân & chia sẻ mạng",
                notificationContent = "2 thiết bị đã kết nối",
            ) as? HotspotState.OnConnected)?.clients,
        )

        assertEquals(
            5,
            (HotspotNotificationParser.parseNotification(
                notificationTitle = "Chia sẻ kết nối Internet (Hotspot)",
                notificationContent = "5 thiết bị kết nối",
            ) as? HotspotState.OnConnected)?.clients,
        )

        // Screenshot 2: 1 device connected via Wi-Fi sharing
        assertEquals(
            1,
            (HotspotNotificationParser.parseNotification(
                notificationTitle = "1 thiết bị được kết nối qua Chia sẻ Wi-Fi.",
                notificationContent = "Nhấn để thiết lập.",
            ) as? HotspotState.OnConnected)?.clients,
        )
    }

    @Test
    fun testParseNonHotspotNotification() {
        assertNull(
            HotspotNotificationParser.parseNotification(
                notificationTitle = "Cập nhật ứng dụng",
                notificationContent = "Tải xuống hoàn tất"
            )
        )

        // General sharing notifications without hotspot/wifi/network/internet/tether/etc. keywords
        assertNull(
            HotspotNotificationParser.parseNotification(
                notificationTitle = "Đã bật chia sẻ vị trí",
                notificationContent = "Không có thiết bị nào kết nối"
            )
        )

        assertNull(
            HotspotNotificationParser.parseNotification(
                notificationTitle = "Chia sẻ tệp qua Bluetooth",
                notificationContent = "1 tệp đã nhận"
            )
        )
    }
}
