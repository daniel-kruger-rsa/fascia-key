import ExpoModulesCore
import LocalAuthentication
import Security

// The Fascia passport key in the Secure Enclave: EC P-256, this device only, usable only with a
// passcode set; signing needs Face ID, Touch ID or the passcode, and one unlock covers 300 seconds.
// The simulator has no Secure Enclave and gets a software key, reported as hardware: false. Bytes
// cross to JavaScript as base64url without padding; signatures leave as DER. The host app must
// declare NSFaceIDUsageDescription (the package's config plugin adds it).
//
// Keys, each with its own tag: `device`, the passport's key; `agent`, a community's key held by its
// custodian; and `agent:<slot>`, one community's key each, so a custodian can hold several.
private let tags = ["device": "fascia.device.v1", "agent": "fascia.agent.v1"]
private let slotPattern = try! NSRegularExpression(pattern: "^agent:([a-z0-9]{8,32})$")
private let reuseSeconds: TimeInterval = 300

final class NoDeviceLockException: Exception {
  override var code: String { "no_device_lock" }
  override var reason: String { "This phone has no passcode. Set one first." }
}

final class NoKeyException: Exception {
  override var code: String { "no_key" }
  override var reason: String { "That key is not on this phone." }
}

final class UnknownKeyException: Exception {
  override var code: String { "unknown_key" }
  override var reason: String { "The key is device, agent or agent:<slot>." }
}

private func tagOf(_ which: String) throws -> Data {
  if let t = tags[which] { return t.data(using: .utf8)! }
  let range = NSRange(which.startIndex..., in: which)
  guard let m = slotPattern.firstMatch(in: which, range: range), let r = Range(m.range(at: 1), in: which) else {
    throw UnknownKeyException()
  }
  return "fascia.agent.\(which[r]).v1".data(using: .utf8)!
}

final class KeyFailedException: GenericException<String> {
  override var code: String { "key_failed" }
  override var reason: String { param }
}

// A signing failure with the same codes as Android: unlock_cancelled, unlock_locked_out,
// unlock_unavailable, unlock_failed, no_device_lock, or sign_failed.
final class SignException: GenericException<(String, String)> {
  override var code: String { param.0 }
  override var reason: String { param.1 }
}

// The code for an error from SecKeyCreateSignature. Secure Enclave keys report the unlock through
// LocalAuthentication's codes, or as OSStatus values from Security.
private func signCode(_ error: Error) -> String {
  let e = error as NSError
  if e.domain == LAError.errorDomain {
    guard let code = LAError.Code(rawValue: e.code) else { return "unlock_failed" }
    switch code {
    case .userCancel, .systemCancel, .appCancel, .userFallback: return "unlock_cancelled"
    case .biometryLockout: return "unlock_locked_out"
    case .passcodeNotSet: return "no_device_lock"
    case .biometryNotAvailable, .biometryNotEnrolled: return "unlock_unavailable"
    default: return "unlock_failed"
    }
  }
  switch Int32(truncatingIfNeeded: e.code) {
  case errSecUserCanceled: return "unlock_cancelled"
  case errSecAuthFailed: return "unlock_failed"
  case errSecInteractionNotAllowed: return "unlock_unavailable"
  default: return "sign_failed"
  }
}

public class FasciaKeyModule: Module {
  public func definition() -> ModuleDefinition {
    Name("FasciaKey")

    AsyncFunction("create") { (which: String, userPresence: Bool) -> [String: Any] in
      let tag = try tagOf(which)
      deleteKey(tag)
      var error: Unmanaged<CFError>?
      let enclave = hasSecureEnclave()
      var flags: SecAccessControlCreateFlags = enclave ? [.privateKeyUsage] : []
      if userPresence { flags.insert(.userPresence) }
      guard let access = SecAccessControlCreateWithFlags(nil, kSecAttrAccessibleWhenPasscodeSetThisDeviceOnly, flags, &error) else {
        throw NoDeviceLockException()
      }
      var attributes: [String: Any] = [
        kSecAttrKeyType as String: kSecAttrKeyTypeECSECPrimeRandom,
        kSecAttrKeySizeInBits as String: 256,
        kSecPrivateKeyAttrs as String: [
          kSecAttrIsPermanent as String: true,
          kSecAttrApplicationTag as String: tag,
          kSecAttrAccessControl as String: access,
        ],
      ]
      if enclave { attributes[kSecAttrTokenID as String] = kSecAttrTokenIDSecureEnclave }
      guard SecKeyCreateRandomKey(attributes as CFDictionary, &error) != nil else {
        let message = (error?.takeRetainedValue() as Error?)?.localizedDescription ?? "Key creation failed"
        if message.contains("-25293") || message.lowercased().contains("passcode") { throw NoDeviceLockException() }
        throw KeyFailedException(message)
      }
      return try describe(tag, userPresence: userPresence)
    }

    AsyncFunction("describe") { (which: String) -> [String: Any] in
      try describe(try tagOf(which), userPresence: nil)
    }

    AsyncFunction("exists") { (which: String) -> Bool in
      privateKey(try tagOf(which), context: nil) != nil
    }

    AsyncFunction("delete") { (which: String) in
      deleteKey(try tagOf(which))
    }

    // title is Android's prompt title; iOS shows the app's name instead.
    AsyncFunction("sign") { (which: String, data: String, reason: String, title: String) -> String in
      let tag = try tagOf(which)
      let context = LAContext()
      context.touchIDAuthenticationAllowableReuseDuration = reuseSeconds
      context.localizedReason = reason
      guard let key = privateKey(tag, context: context) else { throw NoKeyException() }
      guard let bytes = fromBase64url(data) else { throw KeyFailedException("Data is not base64url") }
      var error: Unmanaged<CFError>?
      guard let signature = SecKeyCreateSignature(key, .ecdsaSignatureMessageX962SHA256, bytes as CFData, &error) as Data? else {
        guard let err = error?.takeRetainedValue() as Error? else { throw SignException(("sign_failed", "Signing failed")) }
        throw SignException((signCode(err), err.localizedDescription))
      }
      return toBase64url(signature)
    }
  }

  private func hasSecureEnclave() -> Bool {
    #if targetEnvironment(simulator)
      return false
    #else
      return true
    #endif
  }

  private func privateKey(_ tag: Data, context: LAContext?) -> SecKey? {
    var query: [String: Any] = [
      kSecClass as String: kSecClassKey,
      kSecAttrApplicationTag as String: tag,
      kSecAttrKeyType as String: kSecAttrKeyTypeECSECPrimeRandom,
      kSecReturnRef as String: true,
    ]
    if let context { query[kSecUseAuthenticationContext as String] = context }
    var item: CFTypeRef?
    guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess, let item else { return nil }
    return (item as! SecKey)
  }

  private func deleteKey(_ tag: Data) {
    let query: [String: Any] = [kSecClass as String: kSecClassKey, kSecAttrApplicationTag as String: tag]
    SecItemDelete(query as CFDictionary)
  }

  private func describe(_ tag: Data, userPresence: Bool?) throws -> [String: Any] {
    guard let key = privateKey(tag, context: nil), let publicKey = SecKeyCopyPublicKey(key) else { throw NoKeyException() }
    var error: Unmanaged<CFError>?
    guard let raw = SecKeyCopyExternalRepresentation(publicKey, &error) as Data?, raw.count == 65 else {
      throw KeyFailedException("Could not read the public key")
    }
    // 0x04 || X || Y to the compressed form 0x02/0x03 || X.
    let x = raw.subdata(in: 1..<33)
    let yIsOdd = raw[64] & 1 == 1
    var compressed = Data([yIsOdd ? 0x03 : 0x02])
    compressed.append(x)
    // Read from the key itself, not from what was asked for at creation.
    let attributes = SecKeyCopyAttributes(key) as? [String: Any]
    let enclave = (attributes?[kSecAttrTokenID as String] as? String) == (kSecAttrTokenIDSecureEnclave as String)
    var out: [String: Any] = [
      "curve": "P-256",
      "publicKey": toBase64url(compressed),
      "hardware": enclave,
      "securityLevel": enclave ? "secure-enclave" : "software",
    ]
    if let userPresence { out["userPresence"] = userPresence }
    return out
  }

  private func toBase64url(_ data: Data) -> String {
    data.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
  }

  private func fromBase64url(_ s: String) -> Data? {
    var b = s.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
    while b.count % 4 != 0 { b += "=" }
    return Data(base64Encoded: b)
  }
}
