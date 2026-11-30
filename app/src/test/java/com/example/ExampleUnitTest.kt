package com.example

import com.example.data.AccountStatus
import com.example.data.StaffSession
import com.example.data.UserProfile
import com.example.data.WorkerAccount
import com.example.util.AppSessionPrefs
import com.example.util.SecurityUtils
import com.example.util.SessionPreferenceStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun workerDefaults_and_canEditProfile_gate() {
    val worker = WorkerAccount(
      id = "w1",
      shopId = "s1",
      ownerId = "owner1",
      fullName = "Abebe",
      username = "abebe",
      email = "abebe@example.com",
      accountStatus = AccountStatus.ACTIVE.name
    )
    assertFalse(worker.canAddStock)
    assertFalse(worker.canEditStock)
    assertFalse(worker.canDelete)
    assertFalse(worker.canEditProfile)

    val lockedSession = StaffSession.Worker(worker)
    assertFalse(lockedSession.isAdminSession)
    assertFalse(lockedSession.canEditProfile)

    val unlockedSession = StaffSession.Worker(worker.copy(canEditProfile = true))
    assertTrue(unlockedSession.canEditProfile)

    val disabledSession = StaffSession.Worker(
      worker.copy(canEditProfile = true, accountStatus = AccountStatus.INACTIVE.name)
    )
    assertFalse(disabledSession.canEditProfile)

    val adminSession = StaffSession.Admin("owner1", "Boss")
    assertTrue(adminSession.isAdminSession)
    assertTrue(adminSession.canEditProfile)
  }

  @Test
  fun userProfile_preservesContactFields() {
    val profile = UserProfile(
      id = "u1",
      userId = "u1",
      displayName = "Solomon",
      email = "solomon@example.com",
      phone = "+251911223344",
      activeShopId = "shop_1"
    )
    assertEquals("Solomon", profile.displayName)
    assertEquals("solomon@example.com", profile.email)
    assertEquals("+251911223344", profile.phone)
  }

  @Test
  fun sha256_hashing_isDeterministicAndCaseSensitive() {
    val hash1 = SecurityUtils.sha256("abebe@example.com".lowercase())
    val hash2 = SecurityUtils.sha256("abebe@example.com")
    val hash3 = SecurityUtils.sha256("other@example.com")
    assertEquals(64, hash1.length)
    assertEquals(hash1, hash2)
    assertNotEquals(hash1, hash3)
  }

  @Test
  fun autoLogout_and_rememberMe_rulesWorkAccurately() {
    val base = 1_000_000_000L
    val defaults = AppSessionPrefs()
    assertEquals(5, defaults.autoLogoutMinutes)
    assertTrue(defaults.lockOnScreenOff)
    assertTrue(SessionPreferenceStore.AUTO_LOGOUT_OPTIONS_MINUTES.containsAll(listOf(1, 2, 5, 10, 30, 60, 120, 1440, 0)))

    // Off (0) never expires
    assertFalse(SessionPreferenceStore.isSessionExpired(0, base, base + 86_400_000L))
    // 1 min option: active at 50s, expired at 1m
    assertFalse(SessionPreferenceStore.isSessionExpired(1, base, base + 50_000L))
    assertTrue(SessionPreferenceStore.isSessionExpired(1, base, base + 60_000L))
    // 10 min option: active at 9m, expired at 10m
    assertFalse(SessionPreferenceStore.isSessionExpired(10, base, base + 9 * 60_000L))
    assertTrue(SessionPreferenceStore.isSessionExpired(10, base, base + 10 * 60_000L))
    // 24h option: active at 23h, expired at 24h
    assertFalse(SessionPreferenceStore.isSessionExpired(1440, base, base + 23 * 3_600_000L))
    assertTrue(SessionPreferenceStore.isSessionExpired(1440, base, base + 24 * 3_600_000L))

    // Remember Me launch unlock check
    val validPrefs = AppSessionPrefs(
      rememberMe = true,
      savedIdentifier = "owner@shop.com",
      savedRoleType = SessionPreferenceStore.ROLE_ADMIN,
      isUnlocked = true,
      autoLogoutMinutes = 60,
      lastActivityMillis = base
    )
    assertTrue(SessionPreferenceStore.shouldAutoUnlockOnLaunch(validPrefs, base + 30 * 60_000L))
    assertFalse(SessionPreferenceStore.shouldAutoUnlockOnLaunch(validPrefs, base + 61 * 60_000L))
    assertFalse(SessionPreferenceStore.shouldAutoUnlockOnLaunch(validPrefs.copy(rememberMe = false), base + 1000L))
  }
}
