package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AccountStatus
import com.example.data.model.CountryDialCodes
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.util.BuddiesMediaUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name and tagline match Buddies identity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Buddies", context.getString(R.string.app_name))
        assertEquals("Your people. Your space.", context.getString(R.string.brand_tagline))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun `india +91 is default country dial code`() {
        val first = CountryDialCodes.all.first()
        assertEquals("+91", first.dialCode)
        assertEquals("India", first.name)
    }

    @Test
    fun `sha256 email hashing normalizes whitespace and case`() {
        val a = BuddiesMediaUtils.sha256Hex("  Friend@Example.com ")
        val b = BuddiesMediaUtils.sha256Hex("friend@example.com")
        assertEquals(a, b)
        assertEquals(64, a.length)
    }

    @Test
    fun `model enum parsing falls back safely for unknown values`() {
        val profile = UserProfile(
            role = "UNKNOWN_ROLE",
            accountStatus = "PENDING"
        )
        assertEquals(UserRole.MEMBER, profile.parsedRole)
        assertEquals(AccountStatus.PENDING, profile.parsedStatus)
        assertEquals(ThemeMode.DARK, com.example.data.model.UserSettings(themeMode = "UNKNOWN").parsedThemeMode)
    }
}
