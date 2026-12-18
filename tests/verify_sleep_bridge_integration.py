"""Static architecture guardrails; not an Android build or device test."""
import unittest
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app/src/main"
SRC = APP / "java/com/lindepuu/mibridge"
NS = "{http://schemas.android.com/apk/res/android}"


class IntegrationBoundaries(unittest.TestCase):
    def setUp(self):
        self.sleep = (SRC / "service/KeepAliveService.kt").read_text(encoding="utf-8")
        self.bridge = (SRC / "service/ComplicationBridgeService.kt").read_text(encoding="utf-8")
        self.sleep_manager = (SRC / "manager/BridgeManager.kt").read_text(encoding="utf-8")
        self.bridge_manager = (SRC / "manager/ComplicationBridgeManager.kt").read_text(encoding="utf-8")
        self.ui = (SRC / "presentation/MiBridgeScreen.kt").read_text(encoding="utf-8")

    def test_components_and_dnd_permission(self):
        root = ET.parse(APP / "AndroidManifest.xml").getroot()
        services = {el.get(NS + "name"): el for el in root.findall("application/service")}
        sleep = services[".service.KeepAliveService"]
        bridge = services[".service.ComplicationBridgeService"]
        self.assertIsNone(sleep.get(NS + "process"))
        self.assertEqual(bridge.get(NS + "process"), ":keepalive")
        for service in (sleep, bridge):
            self.assertEqual(service.get(NS + "exported"), "false")
            self.assertEqual(service.get(NS + "directBootAware"), "true")
            self.assertEqual(service.get(NS + "foregroundServiceType"), "specialUse")
        expiry = next((el for el in root.findall("application/receiver")
                       if el.get(NS + "name") == ".receiver.SleepDndExpiryReceiver"), None)
        self.assertIsNotNone(expiry)
        self.assertIsNone(expiry.get(NS + "process"))
        self.assertEqual(expiry.get(NS + "exported"), "false")
        self.assertIn("android.permission.ACCESS_NOTIFICATION_POLICY",
                      [el.get(NS + "name") for el in root.findall("uses-permission")])

    def test_independent_lifecycle_and_notification_ids(self):
        self.assertIn("NOTIFICATION_ID = 1001", self.sleep)
        self.assertIn("NOTIFICATION_ID = 1002", self.bridge)
        self.assertIn("mi_bridge_keepalive", self.sleep)
        self.assertIn("mi_complication_bridge_keepalive", self.bridge)
        for word in ("SleepMonitor", "AutoSleepDnd", "ACTION_REQUEST_UPDATE_ALL", "ACTION_SCREEN_ON"):
            self.assertNotIn(word, self.bridge)
        self.assertNotIn("ComplicationBridge", self.sleep)
        self.assertNotIn("ComplicationBridge", self.sleep_manager)
        self.assertNotIn("KeepAliveService::class.java", self.bridge_manager)
        self.assertIn("ComplicationBridgeService.stop(context)", self.bridge_manager)
        self.assertIn("KeepAliveService.stop(context)", self.sleep_manager)
        self.assertIn('AutoSleepDnd.retryPending(this@KeepAliveService, "screen on")', self.sleep)
        self.assertIn("AutoSleepDnd.hasAutomaticCleanupPending(context)", self.sleep_manager)

    def test_foreground_status_is_displayed_per_component(self):
        self.assertIn("ForegroundStatus.PROMOTION_FAILED", self.sleep)
        self.assertIn("running = running && promotionError == null", self.bridge)
        self.assertIn("persistedRunning && pid != null && isKeepAliveProcessRunning(context, pid)", self.bridge_manager)
        self.assertIn("it.processName == target && it.pid == expectedPid", self.bridge_manager)
        self.assertIn("when (sleepForegroundStatus)", self.ui)
        self.assertIn("snapshot.foregroundPromotionFailed", self.ui)


if __name__ == "__main__":
    unittest.main()
