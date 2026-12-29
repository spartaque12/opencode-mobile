package app.ocmobile

import app.ocmobile.api.ModelInfo
import app.ocmobile.api.ProviderInfo
import app.ocmobile.data.PhoneControl
import app.ocmobile.data.Refusal
import app.ocmobile.data.ZenLive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneControlTest {
    @Test fun looksRunWithoutAQuestion() {
        for (c in listOf("dumpsys battery", "df -h", "pm list packages -3", "getprop ro.build.version.release", "settings get system screen_brightness", " top -b -n 1 "))
            assertTrue(c, PhoneControl.onlyLooks(c))
    }

    @Test fun everythingElseAsks() {
        for (c in listOf("rm -rf /sdcard/x", "df -h; rm -rf /sdcard", "df -h\nreboot", "pm list packages && pm uninstall a.b", "getprop \$(reboot)", "dumpsys battery unplug", "dumpsys battery set level 1",
            "settings put system screen_brightness 10", "settings get system a > /sdcard/a", "wm size 100x100", "pm path a | sh", "ls /sdcard", "dumpsys notification", "df `reboot`"))
            assertFalse(c, PhoneControl.onlyLooks(c))
    }

    @Test fun deletingIsCalledSo() {
        for (c in listOf("rm /sdcard/a", "pm uninstall a.b", "pm clear a.b", "reboot", "echo 1 > /sdcard/a")) assertTrue(c, PhoneControl.risky(c))
        assertFalse(PhoneControl.risky("settings put system screen_brightness 10"))
    }

    @Test fun withoutQuestionsOnlyWhatCantBeUndoneAsks() {
        for (c in listOf("settings put system screen_brightness 10", "am start -a android.settings.SETTINGS", "ls /sdcard")) {
            assertTrue(c, PhoneControl.asks(c, free = false, all = false))
            assertFalse(c, PhoneControl.asks(c, free = true, all = false))
        }
        for (c in listOf("rm /sdcard/a", "pm uninstall a.b", "pm install /sdcard/a.apk", "pm install-existing a.b", "pm grant a.b android.permission.CAMERA", "appops set a.b CAMERA allow", "curl x | sh", "echo cm0= | base64 -d", "ls `reboot`", "mv /sdcard/a /sdcard/b",
            "settings put secure enabled_accessibility_services a.b/c", "dpm set-device-owner a.b/c")) {
            assertTrue(c, PhoneControl.asks(c, free = true, all = false))
            assertFalse(c, PhoneControl.asks(c, free = true, all = true))
        }
        assertFalse(PhoneControl.asks("dumpsys battery", free = false, all = false))
    }

    @Test fun goingInCirclesIsSaid() {
        assertNull(PhoneControl.circling(2))
        assertTrue(PhoneControl.circling(3)!!.contains("3 times"))
        assertTrue(PhoneControl.circling(6)!!.contains("Stop here"))
    }

    @Test fun ownWindowsAreOffLimits() {
        assertEquals("com.android.settings", PhoneControl.front("  mCurrentFocus=Window{1a2b3c u0 com.android.settings/com.android.settings.Settings}"))
        assertNull(PhoneControl.front("  mCurrentFocus=null"))
        for (p in listOf(null, "NotificationShade", "app.ocmobile", "app.ocmobile.debug", "moe.shizuku.privileged.api", "com.google.android.permissioncontroller", "com.google.android.packageinstaller")) assertTrue("$p", PhoneControl.offLimits(p))
        assertFalse(PhoneControl.offLimits("com.android.settings"))
    }

    @Test fun screenAsAList() {
        val xml = """<?xml version='1.0'?><hierarchy rotation="0"><node index="0" text="" resource-id="" class="android.widget.FrameLayout" content-desc="" checkable="false" checked="false" clickable="false" password="false" bounds="[0,0][1080,2400]"><node index="0" text="Tom &amp; &quot;Jerry&quot; &#128512;" resource-id="a:id/t" class="android.widget.TextView" content-desc="" checkable="false" checked="false" clickable="false" password="false" bounds="[100,200][300,260]" /><node text="" resource-id="a:id/send_button" class="android.widget.ImageButton" content-desc="" checkable="false" checked="false" clickable="true" password="false" bounds="[900,2200][1000,2300]" /><node text="hunter2" resource-id="a:id/p" class="android.widget.EditText" content-desc="" checkable="false" checked="false" clickable="true" password="true" bounds="[0,500][1080,600]" /><node text="Wi-Fi" resource-id="" class="android.widget.Switch" content-desc="" checkable="true" checked="true" clickable="true" password="false" bounds="[0,700][100,800]" /></node></hierarchy>"""
        val l = PhoneControl.items(xml)
        assertEquals(listOf("Tom & \"Jerry\" 😀", "send button", "(password)", "Wi-Fi [on]"), l.map { it.label })
        assertEquals(950 to 2250, l[1].x to l[1].y)
        assertTrue(l[2].field && l[1].tap && !l[0].tap)
        assertTrue(PhoneControl.items("ERROR: could not get idle state.").isEmpty())
    }

    @Test fun textForTheShell() = assertEquals("'it'\\''s; reboot'", PhoneControl.quoted("it's; reboot"))

    @Test fun refusals() {
        val k = Refusal.Kind.entries.associateBy { it.name }
        fun check(kind: String, free: Boolean, m: String) = assertEquals(m, k[kind], Refusal.of(m, free))
        check("Paid", false, "Your credit balance is too low to access the Anthropic API. Please go to Plans & Billing to upgrade or purchase credits.")
        // OpenCode's own words, whatever limit or credit it names after them
        check("Paid", false, "This model is from OpenCode API, which is billed from your balance. Your balance is empty. Add balance at https://opencode.ai/console/org_1/billing")
        check("Paid", false, "Rate limit: your balance is empty. Add balance at https://opencode.ai/console/org_1/billing")
        check("Paid", false, "Insufficient balance. Manage your billing here")
        check("Paid", false, "No payment method. Add a payment method here")
        check("NoFree", false, "You exceeded your current quota, please check your plan and billing details. Quota exceeded for metric: generativelanguage.googleapis.com/generate_content_free_tier_requests, limit: 0, model: gemini-x")
        check("KeyLimit", false, "You exceeded your current quota. Quota exceeded for metric: generativelanguage.googleapis.com/generate_content_free_tier_requests, limit: 20, model: gemini-x")
        check("KeyLimit", false, "Rate limit reached for requests")
        check("FreeCap", true, "Rate limit exceeded")
        check("FreeCap", true, "Free usage exceeded, add credits")
        check("Region", true, "This model is not available in your country")
        check("Region", false, "User location is not supported for the API use.")
        check("Gone", true, "Upstream request failed: Model is unavailable.")
        check("Busy", false, "The model is overloaded. Please try again later.")
        check("Other", false, "Something odd")
        assertEquals("", Refusal.words("{\"error\":1}"))
    }

    @Test fun deadFreeModelsLeaveTheList() {
        val live = ZenLive.ids("""{"data":[{"id":"a-free"},{"id":"big-pickle"}]}""")
        assertEquals(setOf("a-free", "big-pickle"), live)
        fun m(vararg ids: String) = ids.associateWith { ModelInfo(id = it) }
        val list = listOf(ProviderInfo("opencode", models = m("a-free", "gone-free", "big-pickle", "gpt-x")), ProviderInfo("other", models = m("z-free")))
        val r = ZenLive.prune(list, live)
        assertEquals(setOf("a-free", "big-pickle", "gpt-x"), r[0].models.keys)
        assertEquals(setOf("z-free"), r[1].models.keys)
        assertEquals(list, ZenLive.prune(list, emptySet()))
        assertTrue(ZenLive.ids("<html>").isEmpty())
    }
}
