package org.opencult.scale.core.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SupabaseSyncTest {

    private lateinit var ctx: Context
    private lateinit var db: OpenCultDatabase
    private lateinit var repo: OpenCultRepository
    private lateinit var vault: SecureVault
    private lateinit var engine: SupabaseSyncEngine

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = OpenCultRepository(db)
        vault = SecureVault(ctx)
        engine = SupabaseSyncEngine(
            context = ctx,
            config = SupabaseConfig(url = "", anonKey = ""),
            vault = vault,
            db = db,
            repository = repo,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun oauth_redirect_sanitizer_accepts_only_opencult_auth_callback_and_rejects_foreign_hosts() {
        val good = Intent(Intent.ACTION_VIEW, Uri.parse("opencult://auth/callback#access_token=abc")).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val badHost = Intent(Intent.ACTION_VIEW, Uri.parse("https://evil.example.com/auth/callback"))
        val badPath = Intent(Intent.ACTION_VIEW, Uri.parse("opencult://auth/other"))

        assertThat(OAuthRedirectSanitizer.sanitizeCallbackIntent(good)?.dataString)
            .isEqualTo("opencult://auth/callback#access_token=abc")
        assertThat(OAuthRedirectSanitizer.sanitizeCallbackIntent(badHost)).isNull()
        assertThat(OAuthRedirectSanitizer.sanitizeCallbackIntent(badPath)).isNull()
    }

    @Test
    fun secure_vault_encrypts_and_restores_sensitive_tokens() {
        vault.putEncryptedString("tok_key", "hc-token-value-123")
        assertThat(vault.getEncryptedString("tok_key")).isEqualTo("hc-token-value-123")
        vault.putEncryptedString("tok_key", null)
        assertThat(vault.getEncryptedString("tok_key")).isNull()
    }

    @Test
    fun realtime_ignores_self_echo_mutation_id_and_applies_remote_measurement() = runTest {
        val selfJson = Json.parseToJsonElement(
            """
            {
              "id": "m-101",
              "account_id": "acc-1",
              "profile_id": "p-1",
              "scale_device_id": null,
              "measured_at": "2026-11-26T08:30:00Z",
              "source": "ble_8e_handles",
              "assignment_state": "confirmed",
              "weight_kg": 74.8,
              "heart_rate_bpm": 68,
              "impedance_50khz_ohm": 540.0,
              "impedance_high_ohm": 520.35,
              "metrics_json": {"weight_kg": 74.8},
              "provenance_json": {"weight_kg": "DIRECT_HARDWARE"},
              "notes": null,
              "mutation_id": "mut-self-1",
              "created_at": "2026-11-26T08:30:00Z",
              "updated_at": "2026-11-26T08:30:00Z",
              "deleted_at": null
            }
            """.trimIndent(),
        ).jsonObject

        engine.recordSelfMutationId("mut-self-1")
        engine.applyRemoteRecordJson(selfJson)
        assertThat(db.measurementDao().getById("m-101")).isNull()

        val peerJson = Json.parseToJsonElement(
            selfJson.toString().replace("mut-self-1", "mut-peer-2"),
        ).jsonObject
        engine.applyRemoteRecordJson(peerJson)
        val stored = db.measurementDao().getById("m-101")
        assertThat(stored).isNotNull()
        assertThat(stored!!.weightKg).isWithin(0.01).of(74.8)
    }

    @Test
    fun active_member_session_broadcasts_reactively_and_persists_settings() {
        val session = ActiveMemberSession(vault)
        assertThat(session.activeProfileId.value).isNull()
        assertThat(session.memberLockEnabled.value).isFalse()
        assertThat(session.soundFeedbackEnabled.value).isTrue()

        session.selectActiveProfile("profile-42")
        session.setMemberLockEnabled(true)
        session.setSoundFeedbackEnabled(false)
        session.setRestingHrOptInEnabled(true)
        session.setBackgroundHcReadEnabled(true)

        val reloaded = ActiveMemberSession(vault)
        assertThat(reloaded.activeProfileId.value).isEqualTo("profile-42")
        assertThat(reloaded.memberLockEnabled.value).isTrue()
        assertThat(reloaded.soundFeedbackEnabled.value).isFalse()
        assertThat(reloaded.restingHrOptInEnabled.value).isTrue()
        assertThat(reloaded.backgroundHcReadEnabled.value).isTrue()
    }

    @Test
    fun email_validator_blocks_disposable_domains_subdomains_and_weak_passwords_while_allowing_real_mail() {
        assertThat(EmailSecurityValidator.validateEmailForAuth("bot@mailinator.com"))
            .isInstanceOf(EmailValidationResult.Invalid::class.java)
        assertThat(EmailSecurityValidator.validateEmailForAuth("spam@sub.yopmail.com"))
            .isInstanceOf(EmailValidationResult.Invalid::class.java)
        assertThat(EmailSecurityValidator.validateEmailForAuth("local@dev.local"))
            .isInstanceOf(EmailValidationResult.Invalid::class.java)
        assertThat(EmailSecurityValidator.validateEmailForAuth("fake@example.com"))
            .isInstanceOf(EmailValidationResult.Invalid::class.java)

        val valid = EmailSecurityValidator.validateEmailForAuth("Alice+OpenCult@Gmail.com")
        assertThat(valid).isEqualTo(EmailValidationResult.Valid("alice+opencult@gmail.com"))

        assertThat(EmailSecurityValidator.validatePasswordForAuth("weak12"))
            .isInstanceOf(PasswordValidationResult.Invalid::class.java)
        assertThat(EmailSecurityValidator.validatePasswordForAuth("onlylowercase1"))
            .isInstanceOf(PasswordValidationResult.Invalid::class.java)
        assertThat(EmailSecurityValidator.validatePasswordForAuth("OpenCult2026"))
            .isEqualTo(PasswordValidationResult.Valid)
    }

    @Test
    fun turnstile_web_bridge_escapes_site_key_and_enforces_url_allowlist() {
        val html = TurnstileWebBridge.buildChallengeHtml("0x4AAA\"<script>alert(1)</script>", darkTheme = true)
        assertThat(html).contains("https://challenges.cloudflare.com/turnstile/v0/api.js")
        assertThat(html).contains("sitekey: '0x4AAAscriptalert1script'")
        assertThat(html).contains("theme: 'dark'")
        assertThat(html).contains("Content-Security-Policy")
        assertThat(html).doesNotContain("OpenCultTurnstile")

        assertThat(TurnstileWebBridge.parseNavigationUrl("https://auth.opencult.local/turnstile-callback?token=cf-tok-123"))
            .isEqualTo(TurnstileNavigationDirective.Token("cf-tok-123"))
        assertThat(TurnstileWebBridge.parseNavigationUrl("https://auth.opencult.local/turnstile-error?code=600"))
            .isEqualTo(TurnstileNavigationDirective.Error("600"))
        assertThat(TurnstileWebBridge.parseNavigationUrl("https://auth.opencult.local/turnstile-expired"))
            .isEqualTo(TurnstileNavigationDirective.Expired)
        assertThat(TurnstileWebBridge.parseNavigationUrl("https://challenges.cloudflare.com/cdn-cgi/challenge-platform/h/b"))
            .isEqualTo(TurnstileNavigationDirective.AllowSubresource)
        assertThat(TurnstileWebBridge.parseNavigationUrl("content://com.android.contacts/contacts"))
            .isEqualTo(TurnstileNavigationDirective.Block)
        assertThat(TurnstileWebBridge.parseNavigationUrl("http://challenges.cloudflare.com/insecure"))
            .isEqualTo(TurnstileNavigationDirective.Block)
        assertThat(TurnstileWebBridge.parseNavigationUrl("https://evil.example.org/phish"))
            .isEqualTo(TurnstileNavigationDirective.Block)
    }

    @Test
    fun signup_and_otp_verify_fail_closed_for_disposable_email_and_forward_turnstile_token_via_mock_http() = runTest {
        val recordedBodies = mutableListOf<Pair<String, String>>()
        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            val bodyText = when (val content = request.body) {
                is TextContent -> content.text
                is OutgoingContent.ByteArrayContent -> content.bytes().decodeToString()
                else -> content.toString()
            }
            recordedBodies.add(path to bodyText)
            val headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            when {
                path.endsWith("/signup") -> respond(
                    content = """{"id":"11111111-1111-1111-1111-111111111111","aud":"authenticated","email":"alex@proton.me"}""",
                    status = HttpStatusCode.OK,
                    headers = headers,
                )
                path.endsWith("/verify") -> respond(
                    content = """
                        {
                          "access_token": "jwt-access-1",
                          "token_type": "bearer",
                          "expires_in": 3600,
                          "refresh_token": "jwt-refresh-1",
                          "user": {"id":"11111111-1111-1111-1111-111111111111","aud":"authenticated","email":"alex@proton.me"}
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headers,
                )
                path.endsWith("/resend") -> respond(
                    content = """{}""",
                    status = HttpStatusCode.OK,
                    headers = headers,
                )
                else -> respond(content = """{}""", status = HttpStatusCode.OK, headers = headers)
            }
        }

        val configuredEngine = SupabaseSyncEngine(
            context = ctx,
            config = SupabaseConfig(
                url = "https://mock.supabase.co",
                anonKey = "public-anon-key",
                turnstileSiteKey = "1x00000000000000000000AA",
            ),
            vault = vault,
            db = db,
            repository = repo,
        ).apply {
            testHttpEngine = mockEngine
            autoSyncOnAuth = false
        }

        // 1. Disposable email blocked locally before hitting network.
        val blocked = configuredEngine.signUpWithEmail("bot@mailinator.com", "OpenCult2026", "tok-1")
        assertThat(blocked.isFailure).isTrue()
        assertThat(recordedBodies).isEmpty()

        // 2. Missing Turnstile token blocked locally before hitting network.
        val missingCaptcha = configuredEngine.signUpWithEmail("alex@proton.me", "OpenCult2026", null)
        assertThat(missingCaptcha.isFailure).isTrue()
        assertThat(recordedBodies).isEmpty()

        // 3. Valid signup forwards captchaToken & enters confirmation wait state.
        val sent = configuredEngine.signUpWithEmail("alex@proton.me", "OpenCult2026", "cf-turnstile-token-99")
        assertThat(sent.isSuccess).isTrue()
        assertThat(sent.getOrThrow()).isEqualTo(AuthActionOutcome.VerificationEmailSent("alex@proton.me"))
        assertThat(recordedBodies.any { (p, b) -> p.endsWith("/signup") && b.contains("cf-turnstile-token-99") }).isTrue()

        // 4. OTP verification confirms account cleanly.
        val verified = configuredEngine.verifyEmailSignupOtp("alex@proton.me", "123456")
        assertThat(verified.isSuccess).isTrue()

        // 5. Resend confirmation passes captcha token too.
        val resent = configuredEngine.resendSignUpConfirmation("alex@proton.me", "cf-turnstile-token-100")
        assertThat(resent.isSuccess).isTrue()
    }

    @Test
    fun pull_remote_changes_paginates_past_1000_rows_for_lifetime_measurements_and_raw_packets() = runTest {
        val totalRows = 1_250
        val accountId = "11111111-1111-1111-1111-111111111111"
        val profileJson = """
            [{
              "id": "p-sync-1",
              "account_id": "$accountId",
              "display_name": "Souvik",
              "avatar_color": "#2185F7",
              "biological_sex": "male",
              "birth_date": "1995-05-14",
              "height_cm": 176.0,
              "activity_level": "moderate",
              "athlete_mode": false,
              "auto_match_window_kg": 2.5,
              "target_weight_kg": 72.0,
              "target_body_fat_pct": 16.0,
              "is_primary_hc_user": true,
              "sort_order": 0,
              "created_at": "2024-01-01T07:00:00Z",
              "updated_at": "2024-01-01T07:00:00Z",
              "deleted_at": null
            }]
        """.trimIndent()

        val allMeasurementsJson = (0 until totalRows).map { i ->
            val ts = java.time.Instant.ofEpochMilli(1_704_096_000_000L + i * 3_600_000L).toString()
            """{"id":"m-sync-$i","account_id":"$accountId","profile_id":"p-sync-1","scale_device_id":null,"measured_at":"$ts","source":"ble_4e_feet","assignment_state":"confirmed","weight_kg":${72.0 + (i % 15) * 0.1},"heart_rate_bpm":65,"impedance_50khz_ohm":505.0,"impedance_high_ohm":null,"metrics_json":{"weight_kg":${72.0 + (i % 15) * 0.1}},"provenance_json":{"weight_kg":"DIRECT_HARDWARE"},"notes":null,"mutation_id":"remote-mut-$i","created_at":"$ts","updated_at":"$ts","deleted_at":null}"""
        }
        val allPacketsJson = (0 until totalRows).map { i ->
            val ts = java.time.Instant.ofEpochMilli(1_704_096_000_000L + i * 3_600_000L).toString()
            """{"id":"pkt-sync-$i","account_id":"$accountId","measurement_id":"m-sync-$i","seq_no":0,"characteristic_uuid":"fff4","packet_type_hex":"0xCF","payload_hex":"cf0001","checksum_valid":true,"decoded_impedances_ohm":[505.0],"captured_at":"$ts"}"""
        }

        val measurementRangesRequested = mutableListOf<Pair<Int, Int>>()
        val packetRangesRequested = mutableListOf<Pair<Int, Int>>()

        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            fun parseRange(): Pair<Int, Int> {
                val rangeHeader = request.headers["Range"]?.removePrefix("items=")?.trim()
                if (!rangeHeader.isNullOrBlank() && "-" in rangeHeader) {
                    val parts = rangeHeader.split("-")
                    val start = parts[0].toIntOrNull() ?: 0
                    val end = parts.getOrNull(1)?.toIntOrNull() ?: (start + 499)
                    return start to end
                }
                val offset = request.url.parameters["offset"]?.toIntOrNull() ?: 0
                val limit = request.url.parameters["limit"]?.toIntOrNull() ?: 500
                return offset to (offset + limit - 1)
            }

            when {
                path.endsWith("/verify") -> respond(
                    content = """
                        {
                          "access_token": "jwt-access-1",
                          "token_type": "bearer",
                          "expires_in": 3600,
                          "refresh_token": "jwt-refresh-1",
                          "user": {"id":"$accountId","aud":"authenticated","email":"alex@proton.me"}
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders,
                )
                path.endsWith("/household_profiles") -> {
                    val (start, end) = parseRange()
                    val body = if (start == 0) profileJson else "[]"
                    respond(content = body, status = HttpStatusCode.OK, headers = jsonHeaders)
                }
                path.endsWith("/scale_devices") -> respond(
                    content = "[]",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders,
                )
                path.endsWith("/measurements") -> {
                    val (start, end) = parseRange()
                    measurementRangesRequested.add(start to end)
                    val slice = if (start < allMeasurementsJson.size) {
                        allMeasurementsJson.subList(start, (end + 1).coerceAtMost(allMeasurementsJson.size))
                    } else {
                        emptyList()
                    }
                    respond(content = "[${slice.joinToString(",")}]", status = HttpStatusCode.OK, headers = jsonHeaders)
                }
                path.endsWith("/raw_ble_packets") -> {
                    val (start, end) = parseRange()
                    packetRangesRequested.add(start to end)
                    val slice = if (start < allPacketsJson.size) {
                        allPacketsJson.subList(start, (end + 1).coerceAtMost(allPacketsJson.size))
                    } else {
                        emptyList()
                    }
                    respond(content = "[${slice.joinToString(",")}]", status = HttpStatusCode.OK, headers = jsonHeaders)
                }
                else -> respond(content = "{}", status = HttpStatusCode.OK, headers = jsonHeaders)
            }
        }

        val syncEngine = SupabaseSyncEngine(
            context = ctx,
            config = SupabaseConfig(
                url = "https://mock.supabase.co",
                anonKey = "public-anon-key",
                turnstileSiteKey = "",
            ),
            vault = vault,
            db = db,
            repository = repo,
        ).apply {
            testHttpEngine = mockEngine
            autoSyncOnAuth = false
        }

        val verifyRes = syncEngine.verifyEmailSignupOtp("alex@proton.me", "123456")
        assertThat(verifyRes.isSuccess).isTrue()

        val applied = syncEngine.pullRemoteChanges(pageSize = 500).getOrThrow()
        assertThat(applied).isAtLeast(totalRows)
        assertThat(measurementRangesRequested).containsExactly(0 to 499, 500 to 999, 1000 to 1499).inOrder()
        assertThat(packetRangesRequested).containsExactly(0 to 499, 500 to 999, 1000 to 1499).inOrder()
        assertThat(repo.getAllMeasurementsForProfile("p-sync-1")).hasSize(totalRows)
        assertThat(repo.getPacketsForMeasurement("m-sync-1249")).hasSize(1)
    }
}
