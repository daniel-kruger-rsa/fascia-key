package network.fascia.key

import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.security.keystore.UserNotAuthenticatedException
import android.util.Base64
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import expo.modules.kotlin.Promise
import expo.modules.kotlin.exception.CodedException
import expo.modules.kotlin.functions.Queues
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec

// The Fascia passport key in the Android Keystore: EC P-256, StrongBox where the phone has one and
// the TEE otherwise. Signing needs the fingerprint, face or device PIN; one unlock covers 300
// seconds, so a run of requests prompts once. A new fingerprint does not invalidate the key. Bytes
// cross to JavaScript as base64url without padding; signatures leave as DER.
//
// Keys, each with its own alias: `device`, the passport's key; `agent`, a community's key held by its
// custodian; and `agent:<slot>`, one community's key each, so a custodian can hold several.
private val ALIASES = mapOf("device" to "fascia.device.v1", "agent" to "fascia.agent.v1")
private val SLOT = Regex("^agent:([a-z0-9]{8,32})$")
private const val REUSE_SECONDS = 300

class NoDeviceLockException : CodedException("no_device_lock", "This phone has no screen lock. Set a PIN, pattern or password first.", null)
class NoKeyException : CodedException("no_key", "That key is not on this phone.", null)
class UnknownKeyException : CodedException("unknown_key", "The key is device, agent or agent:<slot>.", null)
// The phone made the key unusable, as Android does when the screen lock is removed. Make a new key.
class KeyInvalidatedException : CodedException("key_invalidated", "The phone no longer allows this key. Make a new one.", null)

private fun aliasOf(which: String) = ALIASES[which]
  ?: SLOT.matchEntire(which)?.let { "fascia.agent.${it.groupValues[1]}.v1" }
  ?: throw UnknownKeyException()

class FasciaKeyModule : Module() {
  private val context: Context
    get() = appContext.reactContext ?: throw IllegalStateException("No React context")

  override fun definition() = ModuleDefinition {
    Name("FasciaKey")

    AsyncFunction("create") { which: String, userPresence: Boolean ->
      val alias = aliasOf(which)
      val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
      if (userPresence && !keyguard.isDeviceSecure) throw NoDeviceLockException()
      val keyStore = keyStore()
      if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
      val strongBoxAvailable = Build.VERSION.SDK_INT >= 28 && context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
      try {
        generate(alias, userPresence, strongBoxAvailable)
      } catch (e: Exception) {
        // Some phones advertise StrongBox but refuse this key there; fall back to the TEE.
        if (strongBoxAvailable && (Build.VERSION.SDK_INT >= 28 && e is StrongBoxUnavailableException)) generate(alias, userPresence, false) else throw e
      }
      describe(alias)
    }

    AsyncFunction("describe") { which: String ->
      val alias = aliasOf(which)
      if (!keyStore().containsAlias(alias)) throw NoKeyException()
      describe(alias)
    }

    AsyncFunction("exists") { which: String ->
      keyStore().containsAlias(aliasOf(which))
    }

    AsyncFunction("delete") { which: String ->
      val alias = aliasOf(which)
      val keyStore = keyStore()
      if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }

    // Runs on the main thread: the fingerprint prompt must be shown from it.
    AsyncFunction("sign") { which: String, data: String, reason: String, title: String, promise: Promise ->
      val alias = try {
        aliasOf(which)
      } catch (e: UnknownKeyException) {
        promise.reject(e)
        return@AsyncFunction
      }
      val privateKey = keyStore().getKey(alias, null) as? PrivateKey
      if (privateKey == null) {
        promise.reject(NoKeyException())
        return@AsyncFunction
      }
      val bytes = Base64.decode(data, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
      val sign = {
        val signature = Signature.getInstance("SHA256withECDSA")
        signature.initSign(privateKey)
        signature.update(bytes)
        b64(signature.sign())
      }
      try {
        promise.resolve(sign())
      } catch (e: KeyPermanentlyInvalidatedException) {
        promise.reject(KeyInvalidatedException())
      } catch (e: UserNotAuthenticatedException) {
        askForUnlock(title, reason, promise) {
          try {
            promise.resolve(sign())
          } catch (inner: KeyPermanentlyInvalidatedException) {
            promise.reject(KeyInvalidatedException())
          } catch (inner: Exception) {
            promise.reject("sign_failed", inner.message ?: "Signing failed", inner)
          }
        }
      } catch (e: Exception) {
        promise.reject("sign_failed", e.message ?: "Signing failed", e)
      }
    }.runOnQueue(Queues.MAIN)
  }

  // What the unlock prompt's error means for the member. A fingerprint is never required: the
  // device PIN, pattern or password always works, so a phone with no fingerprint enrolled signs.
  private fun unlockCode(errorCode: Int) = when (errorCode) {
    BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_CANCELED, BiometricPrompt.ERROR_TIMEOUT -> "unlock_cancelled"
    BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "unlock_locked_out"
    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> "no_device_lock"
    BiometricPrompt.ERROR_HW_UNAVAILABLE, BiometricPrompt.ERROR_HW_NOT_PRESENT, BiometricPrompt.ERROR_NO_BIOMETRICS -> "unlock_unavailable"
    else -> "unlock_failed"
  }

  private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

  private fun generate(alias: String, userPresence: Boolean, strongBox: Boolean) {
    val builder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
      .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
      .setDigests(KeyProperties.DIGEST_SHA256)
    if (userPresence) {
      builder.setUserAuthenticationRequired(true)
      if (Build.VERSION.SDK_INT >= 30) {
        builder.setUserAuthenticationParameters(REUSE_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
      } else {
        @Suppress("DEPRECATION")
        builder.setUserAuthenticationValidityDurationSeconds(REUSE_SECONDS)
      }
      builder.setInvalidatedByBiometricEnrollment(false)
    }
    if (strongBox && Build.VERSION.SDK_INT >= 28) builder.setIsStrongBoxBacked(true)
    val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
    generator.initialize(builder.build())
    generator.generateKeyPair()
  }

  // The public key as a compressed P-256 point (33 bytes), and where the private key lives.
  private fun describe(alias: String): Map<String, Any> {
    val keyStore = keyStore()
    val publicKey = keyStore.getCertificate(alias).publicKey as ECPublicKey
    val privateKey = keyStore.getKey(alias, null) as PrivateKey
    val info = KeyFactory.getInstance(privateKey.algorithm, "AndroidKeyStore").getKeySpec(privateKey, KeyInfo::class.java)
    val level = if (Build.VERSION.SDK_INT >= 31) {
      when (info.securityLevel) {
        KeyProperties.SECURITY_LEVEL_STRONGBOX -> "strongbox"
        KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "tee"
        else -> "software"
      }
    } else {
      // Before API 31 Android does not say which hardware holds a key. A phone without StrongBox can
      // only have used the TEE; on one with StrongBox the key is in one of the two, so say hardware.
      @Suppress("DEPRECATION")
      val inside = info.isInsideSecureHardware
      val hasStrongBox = Build.VERSION.SDK_INT >= 28 && context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
      if (!inside) "software" else if (hasStrongBox) "hardware" else "tee"
    }
    return mapOf(
      "curve" to "P-256",
      "publicKey" to b64(compress(publicKey)),
      "hardware" to (level != "software"),
      "securityLevel" to level,
      "userPresence" to info.isUserAuthenticationRequired,
    )
  }

  private fun compress(key: ECPublicKey): ByteArray {
    val x = fixed32(key.w.affineX)
    val prefix: Byte = if (key.w.affineY.testBit(0)) 0x03 else 0x02
    return byteArrayOf(prefix) + x
  }

  private fun fixed32(n: BigInteger): ByteArray {
    val raw = n.toByteArray()
    return when {
      raw.size == 32 -> raw
      raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
      else -> ByteArray(32 - raw.size) + raw
    }
  }

  private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

  private fun askForUnlock(title: String, reason: String, promise: Promise, onUnlocked: () -> Unit) {
    val activity = appContext.currentActivity as? FragmentActivity
    if (activity == null) {
      promise.reject("unlock_unavailable", "The app is not in the foreground", null)
      return
    }
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlocked()
      override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
        promise.reject(unlockCode(errorCode), errString.toString(), null)
      }
    })
    val builder = BiometricPrompt.PromptInfo.Builder()
      .setTitle(title)
      .setSubtitle(reason)
    if (Build.VERSION.SDK_INT >= 30) {
      builder.setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
    } else {
      @Suppress("DEPRECATION")
      builder.setDeviceCredentialAllowed(true)
    }
    prompt.authenticate(builder.build())
  }
}
