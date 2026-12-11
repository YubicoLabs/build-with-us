package com.yubico.quickstart.helpers.credential.operation

import com.yubico.quickstart.helpers.findAlgorithm
import com.yubico.quickstart.helpers.tagForLog
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.fido.client.MultipleAssertionsAvailable
import com.yubico.yubikit.fido.ctap.ClientPin
import com.yubico.yubikit.fido.ctap.CredentialManagement
import com.yubico.yubikit.fido.ctap.Ctap2Session
import com.yubico.yubikit.fido.ctap.PinUvAuthProtocolV2
import com.yubico.yubikit.fido.webauthn.AuthenticatorAssertionResponse
import com.yubico.yubikit.fido.webauthn.ClientExtensionResults
import com.yubico.yubikit.fido.webauthn.PublicKeyCredential
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialDescriptor
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialUserEntity
import com.yubico.quickstart.logging.YOLOLogger as Log
import com.yubico.yubikit.core.util.Pair as YPair

data class ListCredentialsOperation(
    val success: (List<Credential>) -> Unit,
    override val failure: (Throwable) -> Unit,
) : Operation(failure) {

    data class Credential(
        val user: String,
        val rp: String,
        val id: String,
        val algorithm: String
    )

    override operator fun invoke(device: YubiKeyDevice, pin: String?) {
        val connection = device.openConnection(SmartCardConnection::class.java)

        val credentials = try {
            val session = Ctap2Session(connection)
            val clientPin = ClientPin(session, PinUvAuthProtocolV2())
            val token = clientPin.getPinToken(
                (pin ?: "").toCharArray(),
                ClientPin.PIN_PERMISSION_PCMR,
                null
            )

            val management = CredentialManagement(
                session,
                PinUvAuthProtocolV2(),
                token
            )

            val creds: MutableList<Credential> = mutableListOf()
            for (rp in management.enumerateRps()) {
                val receivedCredentials = management.enumerateCredentials(rp.rpIdHash)
                for (credential in receivedCredentials) {
                    val sanitizedKey = credential.publicKey.mapKeys { "${it.key}" }
                    creds.add(
                        Credential(
                            user = credential.user.getOrElse("displayName") { "{NOOUSER}" } as? String ?: "{NULL}",
                            rp = "${rp.rp["id"]}",
                            id = credential.credentialId["id"].toMaybeHex(),
                            algorithm = sanitizedKey.getOrElse("3") {
                                Int.MIN_VALUE
                            }.findMatchingCoseAlgorithm()
                        )
                    )
                }
            }

            creds
        } catch (th: Throwable) {
            Log.e(tagForLog, "Unexpected error.", th)
            emptyList()
        } finally {
            connection.close()
        }

        if (credentials.isNotEmpty()) {
            success(credentials)
        } else {
            failure(
                IllegalStateException("No credentials found.")
            )
        }
    }
}

/* super */ private fun <FIELD_TYPE> Any.unlock(
    fieldName: String,
): FIELD_TYPE? {
    val fieldReflection = javaClass.getDeclaredField(fieldName)
    val wasAccessible = fieldReflection.isAccessible

    return try {
        fieldReflection.isAccessible = true
        fieldReflection.get(this) as? FIELD_TYPE
    } catch (th: Throwable) {
        Log.e(tagForLog, "Couldn't unlock.", th)
        null
    } finally {
        fieldReflection.isAccessible = wasAccessible
    }
}

private val MultipleAssertionsAvailable.credentials: List<PublicKeyCredential>
    get() = (unlock<List<YPair<Ctap2Session.AssertionData, ClientExtensionResults>>>(
        "assertions"
    ) ?: emptyList())
        .map { assertionPair ->
            val assertion = assertionPair.first
            val clientExtensionResults = assertionPair.second

            val user = assertion.user
            val credential = assertion.credential
            val credentialId = credential?.get(PublicKeyCredentialDescriptor.ID) as ByteArray

            val clientDataJson = unlock("clientDataJson") ?: byteArrayOf()
            PublicKeyCredential(
                /* id = */ credentialId,
                /* response = */ AuthenticatorAssertionResponse(
                    /* clientDataJson = */ clientDataJson,
                    /* authenticatorData = */ assertion.authenticatorData,
                    /* signature = */ assertion.signature,
                    /* userHandle = */ user?.get(PublicKeyCredentialUserEntity.ID) as ByteArray,
                ),
                /* clientExtensionResults = */ clientExtensionResults
            )
        }


private fun Any?.toMaybeHex(): String = when (this) {
    null -> "{NULL}"
    is ByteArray -> this.toHexString()
    is String -> this
    else -> "${javaClass.simpleName} is unknown type."
}

private fun Any?.findMatchingCoseAlgorithm(): String = when (this) {
    null -> "{NULL}"
    is Int -> findMatchingCoseAlgorithm()
    is String -> (toInt()).findMatchingCoseAlgorithm()
    else -> "{UNKNOWN CBOR}"
}

private fun Int.findMatchingCoseAlgorithm(): String = findAlgorithm(this)?.name ?: "{UNKNOWN ID: $this}"
